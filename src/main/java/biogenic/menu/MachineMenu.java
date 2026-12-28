package biogenic.menu;

import biogenic.machine.MachineBlockEntity;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModMenus;
import java.util.function.Predicate;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class MachineMenu extends PlantMenu {
    public static final int DATA_COUNT = 6;

    private final Predicate<ItemStack> accepted;

    /** Client side. */
    public MachineMenu(MenuType<?> type, int id, Inventory inventory, Predicate<ItemStack> accepted) {
        this(type, id, inventory, new SimpleContainerData(DATA_COUNT), new ItemStackHandler(MachineBlockEntity.SLOTS), accepted, null);
    }

    public MachineMenu(MenuType<?> type, int id, Inventory inventory, ContainerData data, ItemStackHandler items,
                       Predicate<ItemStack> accepted, @Nullable MachineBlockEntity machine) {
        super(type, id, data, machine);
        this.accepted = accepted;
        for (int slot = 0; slot < MachineBlockEntity.INPUTS; slot++) {
            addSlot(new MachineSlot(items, slot, 26 + slot % 3 * 18, 18 + slot / 3 * 18));
        }
        for (int slot = MachineBlockEntity.INPUTS; slot < MachineBlockEntity.SLOTS; slot++) {
            addSlot(new MachineSlot(items, slot, 122, 18 + (slot - MachineBlockEntity.INPUTS) * 18));
        }
        addPlayerSlots(inventory, 84);
    }

    public static MenuType<?> typeOf(BlockEntityType<?> machine) {
        return machine == ModBlockEntities.SHREDDER.get() ? ModMenus.SHREDDER.get()
                : machine == ModBlockEntities.DISMANTLER.get() ? ModMenus.DISMANTLER.get()
                : machine == ModBlockEntities.DIAMOND_PRESS.get() ? ModMenus.DIAMOND_PRESS.get()
                : machine == ModBlockEntities.GROWTH_CHAMBER.get() ? ModMenus.GROWTH_CHAMBER.get() : ModMenus.METAL_RECYCLER.get();
    }

    @Override
    protected void moveIntoPlant(ItemStack stack) {
        moveItemStackTo(stack, 0, MachineBlockEntity.INPUTS, false);
    }

    public int energy() {
        return combine(0, 1);
    }

    /** 0 to 100 */
    public int progress() {
        return data.get(2);
    }

    /** In mB, only for machines that need gas. */
    public int gas() {
        return combine(4, 5);
    }

    public MachineBlockEntity.Status status() {
        return MachineBlockEntity.Status.values()[data.get(3)];
    }

    private class MachineSlot extends SlotItemHandler {
        MachineSlot(ItemStackHandler items, int index, int x, int y) {
            super(items, index, x, y);
        }

        // The client has no machine to ask.
        @Override
        public boolean mayPlace(ItemStack stack) {
            return getSlotIndex() < MachineBlockEntity.INPUTS && accepted.test(stack);
        }

        // Shift-clicks change the stack in place, writing it back makes the machine save.
        @Override
        public void setChanged() {
            ((ItemStackHandler) getItemHandler()).setStackInSlot(getSlotIndex(), getItem());
        }
    }
}
