package biogenic.menu;

import biogenic.multiblock.HollowPlantBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Shows a window of the trash slots that can be scrolled. The server moves the window, the client only sees the slots
 * inside of it.
 */
public abstract class HollowPlantMenu extends PlantMenu {
    public static final int COLUMNS = 4;
    public static final int ROWS = 3;
    public static final int PLAYER_TOP = 102;
    /** This plus the row that should be on top. Smaller numbers are free for other buttons. */
    public static final int BUTTON_SCROLL = 2;

    @Nullable
    private final HollowPlantBlockEntity plant;
    private final DataSlot firstRow = DataSlot.standalone();

    protected HollowPlantMenu(MenuType<?> type, int id, ContainerData data, @Nullable HollowPlantBlockEntity plant) {
        super(type, id, data, plant);
        this.plant = plant;
        addDataSlot(firstRow);
        IItemHandler window = plant == null ? new ItemStackHandler(COLUMNS * ROWS) : new Window(plant.trash());
        for (int slot = 0; slot < COLUMNS * ROWS; slot++) {
            addSlot(new TrashSlot(window, slot, 8 + slot % COLUMNS * 18, 18 + slot / COLUMNS * 18));
        }
    }

    protected abstract boolean accepts(ItemStack stack);

    /** Number of hollow blocks. Each one unlocks a slot. */
    public int volume() {
        return data.get(1);
    }

    public int firstRow() {
        return Math.clamp(firstRow.get(), 0, lastRow());
    }

    /** Highest value for {@link #firstRow()}. */
    public int lastRow() {
        return Math.max(0, Math.ceilDiv(volume(), COLUMNS) - ROWS);
    }

    public boolean isLocked(int windowSlot) {
        return firstRow() * COLUMNS + windowSlot >= volume();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (plant == null || id < BUTTON_SCROLL) {
            return false;
        }
        firstRow.set(Math.clamp((long) id - BUTTON_SCROLL, 0, lastRow()));
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // The client does not know the slots outside of the window, so it waits for the server.
        if (plant == null && index >= machineSlots() && accepts(getSlot(index).getItem())) {
            return ItemStack.EMPTY;
        }
        return super.quickMoveStack(player, index);
    }

    @Override
    protected void moveIntoPlant(ItemStack stack) {
        if (plant != null) {
            stack.setCount(ItemHandlerHelper.insertItemStacked(plant.trash(), stack.copy(), false).getCount());
        }
    }

    private class TrashSlot extends SlotItemHandler {
        TrashSlot(IItemHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !isLocked(getSlotIndex()) && accepts(stack);
        }
    }

    private class Window implements IItemHandlerModifiable {
        private final IItemHandlerModifiable all;

        Window(IItemHandlerModifiable all) {
            this.all = all;
        }

        private int real(int slot) {
            return firstRow() * COLUMNS + slot;
        }

        @Override
        public int getSlots() {
            return COLUMNS * ROWS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return all.getStackInSlot(real(slot));
        }

        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            all.setStackInSlot(real(slot), stack);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return all.insertItem(real(slot), stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return all.extractItem(real(slot), amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return all.getSlotLimit(real(slot));
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return all.isItemValid(real(slot), stack);
        }
    }
}
