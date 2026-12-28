package biogenic.menu;

import biogenic.multiblock.ControllerBlockEntity;
import biogenic.registry.ModMenus;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import org.jetbrains.annotations.Nullable;

public class PowerPlantMenu extends PlantMenu {
    public static final int DATA_COUNT = 7;

    /** Client side. */
    public PowerPlantMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainerData(DATA_COUNT), null);
    }

    public PowerPlantMenu(int id, Inventory inventory, ContainerData data, @Nullable ControllerBlockEntity controller) {
        super(ModMenus.POWER_PLANT.get(), id, data, controller);
        addPlayerSlots(inventory, 84);
    }

    public int gas() {
        return combine(0, 5);
    }

    public int energy() {
        return combine(1, 2);
    }

    public int energyPerTick() {
        return combine(3, 4);
    }

    public int size() {
        return data.get(6);
    }
}
