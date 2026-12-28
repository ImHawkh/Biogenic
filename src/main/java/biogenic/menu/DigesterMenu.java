package biogenic.menu;

import biogenic.GasValue;
import biogenic.multiblock.DigesterBlockEntity;
import biogenic.registry.ModMenus;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.SimpleContainerData;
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
public class DigesterMenu extends PlantMenu {
    public static final int DATA_COUNT = 8;
    public static final int COLUMNS = 4;
    public static final int ROWS = 3;
    public static final int PLAYER_TOP = 102;
    public static final int BUTTON_DESTROY_GAS = 0;
    public static final int BUTTON_DESTROY_COMPOST = 1;
    /** This plus the row that should be on top. */
    public static final int BUTTON_SCROLL = 2;

    @Nullable
    private final DigesterBlockEntity digester;
    private final DataSlot firstRow = DataSlot.standalone();

    /** Client side. */
    public DigesterMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainerData(DATA_COUNT), new ItemStackHandler(DigesterBlockEntity.COMPOST_SLOTS), null);
    }

    public DigesterMenu(int id, Inventory inventory, ContainerData data, IItemHandler compost,
                        @Nullable DigesterBlockEntity digester) {
        super(ModMenus.DIGESTER.get(), id, data, digester);
        this.digester = digester;
        addDataSlot(firstRow);
        IItemHandler window = digester == null ? new ItemStackHandler(COLUMNS * ROWS) : new Window(digester.trash());
        for (int slot = 0; slot < COLUMNS * ROWS; slot++) {
            addSlot(new TrashSlot(window, slot, 8 + slot % COLUMNS * 18, 18 + slot / COLUMNS * 18));
        }
        for (int slot = 0; slot < DigesterBlockEntity.COMPOST_SLOTS; slot++) {
            addSlot(new SlotItemHandler(compost, slot, 122, 18 + slot * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        addPlayerSlots(inventory, PLAYER_TOP);
    }

    public int gas() {
        return combine(0, 5);
    }

    /** Number of hollow blocks. Each one unlocks a slot. */
    public int volume() {
        return data.get(1);
    }

    public DigesterBlockEntity.Status status() {
        DigesterBlockEntity.Status[] values = DigesterBlockEntity.Status.values();
        return values[Math.clamp(data.get(2), 0, values.length - 1)];
    }

    /** 0 to 100. */
    public int progress() {
        return data.get(3);
    }

    public int gasPerSecond() {
        return combine(4, 7);
    }

    public boolean destroysGas() {
        return (data.get(6) & 1) != 0;
    }

    public boolean destroysCompost() {
        return (data.get(6) & 2) != 0;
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
        if (digester == null) {
            return false;
        }
        if (id == BUTTON_DESTROY_GAS) {
            digester.toggleDestroyGas();
        } else if (id == BUTTON_DESTROY_COMPOST) {
            digester.toggleDestroyCompost();
        } else {
            firstRow.set(Math.clamp((long) id - BUTTON_SCROLL, 0, lastRow()));
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // The client does not know the slots outside of the window, so it waits for the server.
        if (digester == null && index >= COLUMNS * ROWS + DigesterBlockEntity.COMPOST_SLOTS && GasValue.of(getSlot(index).getItem()) > 0) {
            return ItemStack.EMPTY;
        }
        return super.quickMoveStack(player, index);
    }

    @Override
    protected void moveIntoPlant(ItemStack stack) {
        if (digester != null) {
            stack.setCount(ItemHandlerHelper.insertItemStacked(digester.trash(), stack.copy(), false).getCount());
        }
    }

    private class TrashSlot extends SlotItemHandler {
        TrashSlot(IItemHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !isLocked(getSlotIndex()) && GasValue.of(stack) > 0;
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
