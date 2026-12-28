package biogenic.multiblock;

import biogenic.InfoSource;
import biogenic.Transport;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.EmptyItemHandler;

/** Hollow box, 3x3x3 to 7x7x10 blocks, that is filled with items. */
public abstract class HollowPlantBlockEntity extends ControllerBlockEntity {
    /** Hollow blocks in the biggest box. */
    public static final int MAX_VOLUME = 5 * 5 * 8;
    private static final int FILL_STEPS = 64;
    private static final int ITEM_INTERVAL = 10;
    private static final int LISTED_ITEMS = 4;

    /** One slot per hollow block. */
    protected final ItemStackHandler trash = new ItemStackHandler(MAX_VOLUME) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot < volume && value(stack) > 0;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final IItemHandler trashInput = new InputOnly();
    private final BoxFinder finder;
    private final List<Transport> neededPorts;
    protected int volume;
    private int sentFill = -1;
    // Client only.
    private int shownFill;
    private BlockPos shownMin = BlockPos.ZERO;
    private BlockPos shownSize = BlockPos.ZERO;

    /** @param neededPorts the plant needs at least one of each besides an input for items */
    HollowPlantBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, BoxFinder finder, Transport... neededPorts) {
        super(type, pos, state);
        this.finder = finder;
        this.neededPorts = List.of(neededPorts);
    }

    static BoxFinder finder(Transport... ports) {
        return new BoxFinder(3, 7, 3, 10, 3, 7, false, state -> {
            if (StructureScan.isWall(state)) {
                return true;
            }
            for (Transport port : ports) {
                if (PortBlock.is(state, port)) {
                    return true;
                }
            }
            return false;
        }, BlockState::isAir);
    }

    /** What the plant gets out of an item, 0 if it does not take it. */
    protected abstract int value(ItemStack stack);

    /** Runs every tick while the structure is complete. Returns true if the plant did something. */
    protected abstract boolean run();

    /** Items that leave through output ports. */
    protected IItemHandler products() {
        return EmptyItemHandler.INSTANCE;
    }

    @Override
    protected final boolean work() {
        volume = structure.size();
        if (level.getGameTime() % ITEM_INTERVAL == 0) {
            moveItems();
        }
        boolean worked = run();
        syncFill();
        return worked;
    }

    public ItemStackHandler trash() {
        return trash;
    }

    public int volume() {
        return volume;
    }

    public int trashCount() {
        return count(trash);
    }

    protected static int count(IItemHandler handler) {
        int items = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            items += handler.getStackInSlot(slot).getCount();
        }
        return items;
    }

    @Override
    protected final StructureScan scan() {
        BoxFinder.Result result = finder.find(level, worldPosition, getBlockState().getValue(ControllerBlock.FACING));
        // The hollow inside leaves room for only one complete box.
        BoxFinder.Box box = result.complete().isEmpty() ? result.closest() : result.complete().getFirst();
        List<BlockPos> ports = new ArrayList<>();
        boolean input = false;
        Set<Transport> found = EnumSet.noneOf(Transport.class);
        for (BlockPos cursor : BlockPos.betweenClosed(box.min(), box.max())) {
            BlockState state = level.getBlockState(cursor);
            if (!box.isWall(cursor)) {
                if (!state.isAir()) {
                    return StructureScan.failed(cursor, StructureScan.message("must_be_hollow"));
                }
            } else if (state.getBlock() instanceof PortBlock && finder.wall().test(state)) {
                if (isTaken(cursor)) {
                    return StructureScan.failed(cursor, StructureScan.message("port_taken"));
                }
                ports.add(cursor.immutable());
                input |= PortBlock.is(state, Transport.ITEMS) && !state.getValue(ItemPortBlock.OUTPUT);
                found.add(((PortBlock) state.getBlock()).transport());
            } else if (!StructureScan.isWall(state) && !cursor.equals(worldPosition)) {
                return StructureScan.failed(cursor, StructureScan.wrongBlock(level, cursor));
            }
        }
        if (!input) {
            return StructureScan.failed(worldPosition, StructureScan.message("needs_item_port"));
        }
        for (Transport port : neededPorts) {
            if (!found.contains(port)) {
                return StructureScan.failed(worldPosition, StructureScan.message(port == Transport.GAS ? "needs_gas_port" : "needs_energy_port"));
            }
        }
        return new StructureScan(null, box.min(), box.max(), box.innerVolume(), ports);
    }

    /** Ports fetch trash from the inventories next to them and hand products to them. */
    private void moveItems() {
        for (PortSide side : portSides(Transport.ITEMS)) {
            IItemHandler other = level.getCapability(Capabilities.ItemHandler.BLOCK, side.pos(), side.side());
            if (other == null) {
                continue;
            }
            boolean output = side.port().getBlockState().getValue(ItemPortBlock.OUTPUT);
            IItemHandler from = output ? products() : other;
            IItemHandler to = output ? other : trash;
            for (int slot = 0; slot < from.getSlots() && side.port().left() > 0; slot++) {
                ItemStack offered = from.extractItem(slot, side.port().left(), true);
                if (offered.isEmpty() || !output && value(offered) == 0) {
                    continue;
                }
                int fits = offered.getCount() - ItemHandlerHelper.insertItemStacked(to, offered.copy(), true).getCount();
                if (fits > 0) {
                    ItemStack moving = from.extractItem(slot, fits, false);
                    int count = moving.getCount();
                    ItemStack rest = ItemHandlerHelper.insertItemStacked(to, moving, false);
                    side.port().use(count - rest.getCount());
                    // Only happens if the other inventory promised more room than it has.
                    if (!rest.isEmpty()) {
                        Containers.dropItemStack(level, side.pos().getX(), side.pos().getY() + 1, side.pos().getZ(), rest);
                    }
                }
            }
        }
    }

    /** Uses up items. Things like empty buckets are thrown out. */
    protected ItemStack consume(int slot, int count) {
        ItemStack used = trash.extractItem(slot, count, false);
        if (used.hasCraftingRemainingItem()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(),
                    used.getCraftingRemainingItem().copyWithCount(used.getCount()));
        }
        return used;
    }

    protected void pushGas(FluidTank gas) {
        for (PortSide side : portSides(Transport.GAS)) {
            if (gas.isEmpty()) {
                break;
            }
            IFluidHandler target = level.getCapability(Capabilities.FluidHandler.BLOCK, side.pos(), side.side());
            if (target != null) {
                int amount = Math.min(gas.getFluidAmount(), side.port().left());
                int moved = target.fill(gas.getFluid().copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
                gas.drain(moved, IFluidHandler.FluidAction.EXECUTE);
                side.port().use(moved);
            }
        }
    }

    @Override
    protected void dropContents() {
        drop(trash);
    }

    protected void drop(ItemStackHandler handler) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    handler.getStackInSlot(slot));
            handler.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    protected void addTrashInfo(String key, Consumer<Component> lines) {
        lines.accept(InfoSource.info(key, InfoSource.number(trashCount()), InfoSource.number(volume * 64L)));
        Map<Item, Integer> items = new LinkedHashMap<>();
        for (int slot = 0; slot < trash.getSlots(); slot++) {
            ItemStack stack = trash.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                items.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        items.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).limit(LISTED_ITEMS)
                .forEach(entry -> lines.accept(InfoSource.info("item", InfoSource.number(entry.getValue()),
                        entry.getKey().getDescription())));
    }

    @Override
    IItemHandler portItems(boolean output) {
        return output ? products() : trashInput;
    }

    // --- Fill level behind the glass ---

    @Override
    protected void onFormedChanged() {
        sentFill = -1;
        if (!isFormed()) {
            volume = 0;
            sendToTrackers(getUpdateTag(level.registryAccess()));
        }
    }

    private void syncFill() {
        int items = trashCount();
        int fill = items == 0 ? 0 : Math.clamp((long) items * FILL_STEPS / (volume * 64L), 1, FILL_STEPS);
        if (fill != sentFill) {
            sentFill = fill;
            sendToTrackers(getUpdateTag(level.registryAccess()));
        }
    }

    @Override
    protected void writeClientData(CompoundTag tag) {
        tag.putInt("Fill", isFormed() ? Math.max(sentFill, 0) : 0);
        if (isFormed()) {
            tag.putLong("Min", structure.min().offset(1, 1, 1).asLong());
            tag.putLong("Size", structure.max().subtract(structure.min()).offset(-1, -1, -1).asLong());
        }
    }

    @Override
    protected void readClientData(CompoundTag tag) {
        if (tag.contains("Fill")) {
            shownFill = tag.getInt("Fill");
            shownMin = BlockPos.of(tag.getLong("Min"));
            shownSize = BlockPos.of(tag.getLong("Size"));
        }
    }

    /** Height of the trash in blocks. */
    public float shownHeight() {
        return shownFill * shownSize.getY() / (float) FILL_STEPS;
    }

    /** Lowest hollow block. */
    public BlockPos shownMin() {
        return shownMin;
    }

    /** Size of the hollow part. */
    public BlockPos shownSize() {
        return shownSize;
    }

    // --- Saving ---

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Trash", trash.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        load(trash, tag.getCompound("Trash"), registries);
    }

    /** Worlds from an older version can store fewer slots, so the saved count is ignored. */
    protected static void load(ItemStackHandler handler, CompoundTag saved, HolderLookup.Provider registries) {
        CompoundTag tag = saved.copy();
        tag.putInt("Size", handler.getSlots());
        handler.deserializeNBT(registries, tag);
    }

    /** Ports must not pull trash back out, and only see the slots this plant has room for. */
    private class InputOnly implements IItemHandler {
        @Override
        public int getSlots() {
            return volume;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return trash.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return trash.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return trash.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return trash.isItemValid(slot, stack);
        }
    }
}
