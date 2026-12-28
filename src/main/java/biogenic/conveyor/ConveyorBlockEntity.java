package biogenic.conveyor;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.registry.ModBlockEntities;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/** Carries up to four small stacks. Both sides move them, but only the server hands them over. */
public class ConveyorBlockEntity extends BlockEntity implements InfoSource {
    public static final int CAPACITY = 4;
    static final int LENGTH = 40;
    static final int CENTER = LENGTH / 2;
    /** Two blocks per second. */
    private static final int SPEED = 4;
    private static final int SPACING = LENGTH / CAPACITY;
    /** Pause before asking a full inventory again. */
    private static final int RETRY_TICKS = 8;

    /** Sorted, the stack closest to the end comes first. */
    private final List<BeltItem> items = new ArrayList<>(CAPACITY);
    /** By position of the inventory. */
    private final Map<BlockPos, BlockCapabilityCache<IItemHandler, Direction>> inventories = new HashMap<>();
    private final Map<Side, IItemHandler> inputs = new EnumMap<>(Side.class);
    private final IItemHandler topInput = new Input(null);
    /** When each side last had to wait, so that joining belts take turns. */
    private final long[] waitedAt = {-10, -10, -10, -10};
    private final long[] servedAt = new long[4];
    private long retryAt;

    public ConveyorBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.CONVEYOR.get(), pos, state);
    }

    protected ConveyorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public List<BeltItem> items() {
        return Collections.unmodifiableList(items);
    }

    public Direction facing() {
        return getBlockState().getValue(BeltBlock.FACING);
    }

    protected boolean isStopped() {
        return getBlockState().getValue(BeltBlock.POWERED);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        inventories.clear();
    }

    // --- Moving ---

    void tick() {
        if (items.isEmpty()) {
            return;
        }
        if (isStopped()) {
            for (BeltItem item : items) {
                item.lastPosition = item.position;
            }
            return;
        }
        long time = level.getGameTime();
        int limit = LENGTH;
        for (BeltItem item : items) {
            item.lastPosition = item.position;
            int target = Math.min(item.position + SPEED, limit);
            if (item.movedAt != time && target > item.position) {
                item.position = pass(item, target);
            }
            limit = item.position - SPACING;
        }
        if (!level.isClientSide && items.getFirst().position >= LENGTH && time >= retryAt) {
            deliver(items.getFirst(), time);
        }
    }

    /** Lets a scanner hold stacks back. Returns the new position. */
    protected int pass(BeltItem item, int target) {
        return target;
    }

    private void deliver(BeltItem item, long time) {
        Direction direction = item.to.direction(facing());
        ConveyorBlockEntity next = nextBelt(direction);
        int before = item.stack.getCount();
        if (next != null) {
            if (next.accept(item.stack, next.entry(direction), time)) {
                item.stack = ItemStack.EMPTY;
            }
        } else {
            IItemHandler inventory = inventory(direction);
            if (inventory != null) {
                item.stack = ItemHandlerHelper.insertItem(inventory, item.stack, false);
            }
            if (item.stack.getCount() == before) {
                retryAt = time + RETRY_TICKS;
            }
        }
        boolean moved = item.stack.getCount() < before;
        if (item.stack.isEmpty()) {
            items.remove(item);
        }
        if (moved) {
            changed();
        }
        delivered(item, moved);
    }

    protected void delivered(BeltItem item, boolean moved) {
    }

    /** Moves a stack back to the middle so it can leave on another side. */
    protected void redirect(BeltItem item, Side side) {
        item.to = side;
        item.position = CENTER;
        changed();
    }

    /** Whether the target has room, now or as soon as its stacks have moved on. */
    protected boolean canGive(Side side, ItemStack stack) {
        Direction direction = side.direction(facing());
        ConveyorBlockEntity next = nextBelt(direction);
        if (next != null) {
            return next.isStopped() ? next.hasRoom(0) : next.items.size() < CAPACITY;
        }
        IItemHandler inventory = inventory(direction);
        return inventory != null && ItemHandlerHelper.insertItem(inventory, stack, true).getCount() < stack.getCount();
    }

    private BlockPos front(Direction direction) {
        BlockPos front = worldPosition.relative(direction);
        return shape() == ConveyorBlock.Shape.UP ? front.above() : front;
    }

    /** A belt finds its shape while it is being placed, the state stored in here can still be the one from before. */
    private ConveyorBlock.Shape shape() {
        return ConveyorBlock.shapeOf(level.getBlockState(worldPosition));
    }

    private boolean descends() {
        return shape() == ConveyorBlock.Shape.DOWN;
    }

    @Nullable
    private ConveyorBlockEntity nextBelt(Direction direction) {
        BlockPos front = front(direction);
        if (!level.isLoaded(front)) {
            return null;
        }
        if (level.getBlockEntity(front) instanceof ConveyorBlockEntity belt) {
            return belt.entry(direction) == null || belt.descends() && belt.facing() == direction ? null : belt;
        }
        // A slope down starts one block lower.
        if (level.getBlockEntity(front.below()) instanceof ConveyorBlockEntity belt
                && belt.descends() && belt.facing() == direction && inventory(direction) == null) {
            return belt;
        }
        return null;
    }

    @Nullable
    private IItemHandler inventory(Direction direction) {
        BlockPos front = front(direction);
        if (!level.isLoaded(front) || level.getBlockState(front).getBlock() instanceof BeltBlock) {
            return null;
        }
        return inventories.computeIfAbsent(front, key -> BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK,
                (ServerLevel) level, key, direction.getOpposite())).getCapability();
    }

    // --- Taking stacks ---

    /** The side on which something moving in the given direction arrives. Null if this belt does not take it. */
    @Nullable
    private Side entry(Direction direction) {
        Side side = Side.of(facing(), direction.getOpposite());
        return side == null || side == Side.FRONT || side != Side.BACK && !takesFromSides() ? null : side;
    }

    protected boolean takesFromSides() {
        return getBlockState().getBlock() instanceof ConveyorBlock;
    }

    protected boolean takesFromAbove() {
        return true;
    }

    private boolean hasRoom(int position) {
        if (items.size() >= CAPACITY) {
            return false;
        }
        for (BeltItem item : items) {
            if (Math.abs(item.position - position) < SPACING) {
                return false;
            }
        }
        return true;
    }

    /** Whoever waited longest goes first. */
    private boolean isTurnOf(Side side, long time) {
        for (Side other : Side.values()) {
            if (time - waitedAt[other.ordinal()] <= 2 && servedAt[other.ordinal()] < servedAt[side.ordinal()]) {
                return false;
            }
        }
        return true;
    }

    private boolean accept(ItemStack stack, Side from, long time) {
        if (!hasRoom(0) || !isTurnOf(from, time)) {
            waitedAt[from.ordinal()] = time;
            return false;
        }
        waitedAt[from.ordinal()] = -10;
        servedAt[from.ordinal()] = time;
        add(new BeltItem(stack, 0, from));
        return true;
    }

    private void add(BeltItem item) {
        item.movedAt = level.getGameTime();
        int index = 0;
        while (index < items.size() && items.get(index).position > item.position) {
            index++;
        }
        items.add(index, item);
        added(item);
        changed();
    }

    protected void added(BeltItem item) {
    }

    void pickUp(ItemEntity entity) {
        IItemHandler input = input(takesFromAbove() ? Direction.UP : facing().getOpposite());
        if (input != null) {
            ItemStack rest = input.insertItem(0, entity.getItem(), false);
            if (rest.isEmpty()) {
                entity.discard();
            } else if (rest.getCount() < entity.getItem().getCount()) {
                entity.setItem(rest);
            }
        }
    }

    ItemStack takeFirst() {
        if (items.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = items.removeFirst().stack;
        changed();
        return stack;
    }

    void dropAll() {
        for (BeltItem item : items) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), item.stack);
        }
        items.clear();
    }

    /** For hoppers and other mods. The belt only takes stacks, it never gives any back. */
    @Nullable
    public IItemHandler input(@Nullable Direction side) {
        if (side == null || side.getAxis().isVertical()) {
            return takesFromAbove() ? topInput : null;
        }
        Side from = entry(side.getOpposite());
        return from == null ? null : inputs.computeIfAbsent(from, Input::new);
    }

    private class Input implements IItemHandler {
        @Nullable
        private final Side from;

        Input(@Nullable Side from) {
            this.from = from;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            int position = from == null ? CENTER : 0;
            if (stack.isEmpty() || isRemoved() || !hasRoom(position)) {
                return stack;
            }
            int count = Math.min(stack.getCount(), Math.min(stack.getMaxStackSize(), Config.BELT_STACK.get()));
            if (!simulate) {
                if (from == null) {
                    add(new BeltItem(stack.copyWithCount(count), position, Side.BACK));
                } else if (!accept(stack.copyWithCount(count), from, level.getGameTime())) {
                    return stack;
                }
            }
            return stack.copyWithCount(stack.getCount() - count);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return Config.BELT_STACK.get();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return true;
        }
    }

    // --- Saving and syncing ---

    /** Saves the chunk and tells all players nearby. */
    protected void changed() {
        if (level != null && !level.isClientSide) {
            level.blockEntityChanged(worldPosition);
            BeltUpdate.queue(this);
        }
    }

    /** In single player the client gets the very same objects, so they must not change anymore. */
    protected List<BeltItem> copyItems() {
        return items.stream().map(BeltItem::copy).toList();
    }

    BeltUpdate update() {
        return new BeltUpdate(worldPosition, false, false, copyItems());
    }

    /** Client only. */
    void apply(BeltUpdate update) {
        List<BeltItem> old = List.copyOf(items);
        items.clear();
        for (BeltItem item : update.items()) {
            for (BeltItem known : old) {
                if (known.id == item.id && Math.abs(known.position - item.position) <= SPEED) {
                    item.position = known.position;
                    item.lastPosition = known.lastPosition;
                }
            }
            items.add(item);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (BeltItem item : items) {
            list.add(item.save(registries));
        }
        tag.put("Items", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        for (Tag entry : tag.getList("Items", Tag.TAG_COMPOUND)) {
            BeltItem item = BeltItem.load((CompoundTag) entry, registries);
            if (!item.stack.isEmpty() && items.size() < CAPACITY) {
                items.add(item);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        if (isStopped()) {
            lines.accept(InfoSource.info("stopped").copy().withStyle(ChatFormatting.RED));
        }
        if (items.isEmpty()) {
            lines.accept(InfoSource.info("empty"));
        }
        Map<Item, Integer> counts = new LinkedHashMap<>();
        items.forEach(item -> counts.merge(item.stack.getItem(), item.stack.getCount(), Integer::sum));
        counts.forEach((item, count) -> lines.accept(InfoSource.info("item", InfoSource.number(count), item.getDescription())));
    }
}
