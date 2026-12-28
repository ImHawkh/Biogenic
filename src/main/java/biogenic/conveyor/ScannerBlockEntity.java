package biogenic.conveyor;

import biogenic.GasValue;
import biogenic.InfoSource;
import biogenic.menu.ScannerMenu;
import biogenic.registry.ModBlockEntities;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public class ScannerBlockEntity extends ConveyorBlockEntity implements MenuProvider {
    /** Nine filters each for left, forward and right. */
    public static final int FILTERS = 27;
    public static final Side[] EXITS = {Side.LEFT, Side.FRONT, Side.RIGHT};
    /** Short stops are normal while the next belt moves on. */
    private static final int FULL_TICKS = 40;

    private final SimpleContainer filters = new SimpleContainer(FILTERS) {
        @Override
        public void setChanged() {
            super.setChanged();
            settingsChanged();
        }
    };
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> custom ? 1 : 0;
                case 1 -> rest().ordinal();
                case 2 -> overflow ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return ScannerMenu.DATA_COUNT;
        }
    };

    private boolean checked;
    private boolean custom;
    private boolean overflow;
    /** Both modes keep their own side. */
    private Side wasteRest = Side.RIGHT;
    private Side customRest = Side.RIGHT;

    /** The stack in the middle has nowhere to go. */
    private boolean held;
    private boolean blocked;
    private long stuckSince = -1;
    private long frontFullSince = -1;

    public ScannerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SCANNER.get(), pos, state);
    }

    // --- Settings ---

    public boolean isCustom() {
        return custom;
    }

    public void setCustom(boolean custom) {
        this.custom = custom;
        settingsChanged();
    }

    public Side rest() {
        return custom ? customRest : wasteRest;
    }

    /** Where everything goes that no filter wants. Trash always moves forward, so its rest has to turn. */
    public void setRest(Side side) {
        if (side == Side.BACK || !custom && side == Side.FRONT) {
            return;
        }
        if (custom) {
            customRest = side;
        } else {
            wasteRest = side;
        }
        settingsChanged();
    }

    public boolean overflow() {
        return overflow;
    }

    public void setOverflow(boolean overflow) {
        this.overflow = overflow;
        settingsChanged();
    }

    public SimpleContainer filters() {
        return filters;
    }

    private void settingsChanged() {
        if (level != null && !level.isClientSide) {
            level.blockEntityChanged(worldPosition);
        }
    }

    // Scanners from older worlds do not know their open sides yet.
    @Override
    void tick() {
        if (!checked && !level.isClientSide) {
            checked = true;
            ConveyorBlock.refreshAround(level, worldPosition);
        }
        super.tick();
    }

    // --- Sorting ---

    public Side route(ItemStack stack) {
        if (!custom) {
            return GasValue.of(stack) > 0 ? Side.FRONT : wasteRest;
        }
        for (int slot = 0; slot < FILTERS; slot++) {
            if (ItemFilter.matches(filters.getItem(slot), stack)) {
                return EXITS[slot / 9];
            }
        }
        return customRest;
    }

    @Override
    protected boolean takesFromSides() {
        return false;
    }

    @Override
    protected boolean takesFromAbove() {
        return false;
    }

    // Decided early, so clients know the way before the stack turns.
    @Override
    protected void added(BeltItem item) {
        item.to = route(item.stack);
    }

    @Override
    protected int pass(BeltItem item, int target) {
        if (item.position > CENTER || target <= CENTER) {
            return target;
        }
        if (level.isClientSide) {
            return held ? CENTER : target;
        }
        long time = level.getGameTime();
        Side side = route(item.stack);
        boolean free = canGive(side, item.stack);
        if (!free && mayOverflow(side, item.stack, time)) {
            side = rest();
            free = true;
        }
        if (side != item.to || held == free) {
            item.to = side;
            held = !free;
            changed();
        }
        if (!free) {
            stuck(time);
            return CENTER;
        }
        stuckSince = -1;
        setBlocked(false);
        return target;
    }

    @Override
    protected void delivered(BeltItem item, boolean moved) {
        long time = level.getGameTime();
        if (moved) {
            stuckSince = -1;
            setBlocked(false);
            if (item.to == Side.FRONT) {
                frontFullSince = -1;
            }
        } else if (!canGive(item.to, item.stack)) {
            stuck(time);
            if (mayOverflow(item.to, item.stack, time)) {
                redirect(item, rest());
            }
        }
    }

    private boolean mayOverflow(Side side, ItemStack stack, long time) {
        if (side != Side.FRONT) {
            return false;
        }
        if (frontFullSince < 0) {
            frontFullSince = time;
        }
        return overflow && rest() != Side.FRONT && time - frontFullSince >= FULL_TICKS && canGive(rest(), stack);
    }

    private void stuck(long time) {
        if (stuckSince < 0) {
            stuckSince = time;
        } else if (time - stuckSince >= FULL_TICKS) {
            setBlocked(true);
        }
    }

    public boolean isBlocked() {
        return blocked;
    }

    private void setBlocked(boolean blocked) {
        if (this.blocked != blocked) {
            this.blocked = blocked;
            changed();
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    @Override
    ItemStack takeFirst() {
        held = false;
        stuckSince = -1;
        setBlocked(false);
        return super.takeFirst();
    }

    // --- Saving and syncing ---

    @Override
    BeltUpdate update() {
        return new BeltUpdate(worldPosition, held, blocked, copyItems());
    }

    @Override
    void apply(BeltUpdate update) {
        super.apply(update);
        held = update.held();
        blocked = update.blocked();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Custom", custom);
        tag.putBoolean("Overflow", overflow);
        tag.putByte("WasteRest", (byte) wasteRest.ordinal());
        tag.putByte("CustomRest", (byte) customRest.ordinal());
        CompoundTag filterTag = new CompoundTag();
        ContainerHelper.saveAllItems(filterTag, filters.getItems(), registries);
        tag.put("Filters", filterTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        custom = tag.getBoolean("Custom");
        overflow = tag.getBoolean("Overflow");
        if (tag.contains("WasteRest")) {
            wasteRest = tag.getByte("WasteRest") == Side.LEFT.ordinal() ? Side.LEFT : Side.RIGHT;
            Side side = Side.byIndex(tag.getByte("CustomRest"));
            customRest = side == Side.BACK ? Side.RIGHT : side;
        }
        NonNullList<ItemStack> stacks = filters.getItems();
        stacks.clear();
        ContainerHelper.loadAllItems(tag.getCompound("Filters"), stacks, registries);
    }

    // Filters are only shown in the menu, which syncs them on its own.
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.remove("Filters");
        tag.putBoolean("Held", held);
        tag.putBoolean("Blocked", blocked);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        held = tag.getBoolean("Held");
        blocked = tag.getBoolean("Blocked");
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        lines.accept(Component.translatable(custom ? "gui.biogenic.scanner.custom" : "gui.biogenic.scanner.waste"));
        lines.accept(Component.translatable("gui.biogenic.scanner.rest", rest().title()));
        if (blocked) {
            lines.accept(InfoSource.info("blocked").copy().withStyle(ChatFormatting.RED));
        }
        super.addInfo(lines);
    }

    // --- Menu ---

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ScannerMenu(id, inventory, data, this);
    }
}
