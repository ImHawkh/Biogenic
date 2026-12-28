package biogenic.menu;

import biogenic.multiblock.ControllerBlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** Base for the menus of plants and machines. */
public abstract class PlantMenu extends AbstractContainerMenu {
    protected final ContainerData data;
    /** Only known on the server. */
    @Nullable
    private final BlockEntity machine;
    private int machineSlots;

    protected PlantMenu(MenuType<?> type, int id, ContainerData data, @Nullable BlockEntity machine) {
        super(type, id);
        this.data = data;
        this.machine = machine;
        addDataSlots(data);
    }

    protected void addPlayerSlots(Inventory inventory, int top) {
        machineSlots = slots.size();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, top + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, top + 58));
        }
    }

    /** Slots before the ones of the player. */
    protected int machineSlots() {
        return machineSlots;
    }

    /** Puts as much as possible into the plant and shrinks the stack. */
    protected void moveIntoPlant(ItemStack stack) {
    }

    /** Menu data is sent as 16 bit numbers. */
    protected int combine(int low, int high) {
        return (data.get(low) & 0xFFFF) | (data.get(high) & 0xFFFF) << 16;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        boolean moved;
        if (index >= machineSlots) {
            moveIntoPlant(stack);
        }
        if (stack.getCount() < before.getCount()) {
            moved = true;
        } else if (index < machineSlots) {
            moved = moveItemStackTo(stack, machineSlots, slots.size(), true);
        } else {
            int hotbar = slots.size() - 9;
            moved = index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false)
                    : moveItemStackTo(stack, machineSlots, hotbar, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return machine == null || Container.stillValidBlockEntity(machine, player)
                && !(machine instanceof ControllerBlockEntity controller && !controller.isFormed());
    }
}
