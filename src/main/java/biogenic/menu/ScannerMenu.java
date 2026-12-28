package biogenic.menu;

import biogenic.conveyor.ItemFilter;
import biogenic.conveyor.ScannerBlockEntity;
import biogenic.conveyor.Side;
import biogenic.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Filter slots only hold samples, clicking them never uses up an item. */
public class ScannerMenu extends AbstractContainerMenu {
    public static final int DATA_COUNT = 3;
    public static final int BUTTON_WASTE = 0;
    public static final int BUTTON_CUSTOM = 1;
    public static final int BUTTON_OVERFLOW = 2;
    /** Plus the index of the side. */
    public static final int BUTTON_REST = 3;
    /** Plus two for each slot, plus one to go forward. */
    public static final int BUTTON_CYCLE = 10;
    public static final int GRID_X = 9;
    public static final int GRID_Y = 50;
    public static final int GRID_WIDTH = 62;
    public static final int PLAYER_X = 17;
    public static final int PLAYER_Y = 140;

    private final ContainerData data;
    private final Container filters;
    /** Only known on the server. */
    @Nullable
    private final ScannerBlockEntity scanner;

    public ScannerMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainerData(DATA_COUNT), null);
    }

    public ScannerMenu(int id, Inventory inventory, ContainerData data, @Nullable ScannerBlockEntity scanner) {
        super(ModMenus.SCANNER.get(), id);
        this.data = data;
        this.scanner = scanner;
        filters = scanner == null ? new SimpleContainer(ScannerBlockEntity.FILTERS) : scanner.filters();
        addDataSlots(data);
        for (int slot = 0; slot < ScannerBlockEntity.FILTERS; slot++) {
            addSlot(new FilterSlot(slot, GRID_X + slot / 9 * GRID_WIDTH + slot % 3 * 18, GRID_Y + slot % 9 / 3 * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, PLAYER_X + column * 18, PLAYER_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * 18, PLAYER_Y + 58));
        }
    }

    public boolean isCustom() {
        return data.get(0) != 0;
    }

    public Side rest() {
        return Side.byIndex(data.get(1));
    }

    public boolean overflow() {
        return data.get(2) != 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (scanner == null) {
            return false;
        }
        switch (button) {
            case BUTTON_WASTE -> scanner.setCustom(false);
            case BUTTON_CUSTOM -> scanner.setCustom(true);
            case BUTTON_OVERFLOW -> scanner.setOverflow(!scanner.overflow());
            default -> {
                int cycle = button - BUTTON_CYCLE;
                if (button >= BUTTON_REST && button < BUTTON_REST + Side.values().length) {
                    scanner.setRest(Side.byIndex(button - BUTTON_REST));
                } else if (cycle >= 0 && cycle < ScannerBlockEntity.FILTERS * 2 && isCustom()) {
                    cycle(cycle / 2, cycle % 2 == 1 ? 1 : -1);
                } else {
                    return false;
                }
            }
        }
        return true;
    }

    private void cycle(int slot, int step) {
        ItemStack filter = filters.getItem(slot);
        if (!filter.isEmpty()) {
            filters.setItem(slot, ItemFilter.cycle(filter, step));
        }
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot < 0 || slot >= ScannerBlockEntity.FILTERS) {
            super.clicked(slot, button, type, player);
        } else if (isCustom() && type == ClickType.QUICK_MOVE) {
            cycle(slot, 1);
        } else if (isCustom() && type == ClickType.PICKUP) {
            filters.setItem(slot, getCarried().isEmpty() ? ItemStack.EMPTY : ItemFilter.of(getCarried()));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (index < ScannerBlockEntity.FILTERS || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        int hotbar = slots.size() - 9;
        boolean moved = index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false)
                : moveItemStackTo(stack, ScannerBlockEntity.FILTERS, hotbar, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !(slot instanceof FilterSlot);
    }

    @Override
    public boolean stillValid(Player player) {
        return scanner == null || Container.stillValidBlockEntity(scanner, player);
    }

    private class FilterSlot extends Slot {
        FilterSlot(int slot, int x, int y) {
            super(filters, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean isActive() {
            return isCustom();
        }
    }
}
