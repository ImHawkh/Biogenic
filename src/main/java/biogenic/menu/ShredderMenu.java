package biogenic.menu;

import biogenic.registry.ModMenus;
import biogenic.shredder.ShredderBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class ShredderMenu extends PlantMenu {
    public static final int DATA_COUNT = 4;

    /** Client side. */
    public ShredderMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainerData(DATA_COUNT), new ItemStackHandler(ShredderBlockEntity.SLOTS), null);
    }

    public ShredderMenu(int id, Inventory inventory, ContainerData data, ItemStackHandler items, @Nullable ShredderBlockEntity shredder) {
        super(ModMenus.SHREDDER.get(), id, data, shredder);
        for (int slot = 0; slot < ShredderBlockEntity.INPUTS; slot++) {
            addSlot(new ShredderSlot(items, slot, 26 + slot % 3 * 18, 18 + slot / 3 * 18));
        }
        for (int slot = ShredderBlockEntity.INPUTS; slot < ShredderBlockEntity.SLOTS; slot++) {
            addSlot(new ShredderSlot(items, slot, 122, 18 + (slot - ShredderBlockEntity.INPUTS) * 18));
        }
        addPlayerSlots(inventory, 84);
    }

    @Override
    protected void moveIntoPlant(ItemStack stack) {
        moveItemStackTo(stack, 0, ShredderBlockEntity.INPUTS, false);
    }

    public int energy() {
        return combine(0, 1);
    }

    /** 0 to 100 */
    public int progress() {
        return data.get(2);
    }

    public ShredderBlockEntity.Status status() {
        return ShredderBlockEntity.Status.values()[data.get(3)];
    }

    private static class ShredderSlot extends SlotItemHandler {
        ShredderSlot(ItemStackHandler items, int index, int x, int y) {
            super(items, index, x, y);
        }

        // The client has no shredder to ask.
        @Override
        public boolean mayPlace(ItemStack stack) {
            return getSlotIndex() < ShredderBlockEntity.INPUTS && ShredderBlockEntity.isShreddable(stack);
        }

        // Shift-clicks change the stack in place, writing it back makes the shredder save.
        @Override
        public void setChanged() {
            ((ItemStackHandler) getItemHandler()).setStackInSlot(getSlotIndex(), getItem());
        }
    }
}
