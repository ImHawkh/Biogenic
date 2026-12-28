package biogenic.menu;

import biogenic.FuelValue;
import biogenic.multiblock.IncineratorBlockEntity;
import biogenic.registry.ModMenus;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class IncineratorMenu extends HollowPlantMenu {
    public static final int DATA_COUNT = 8;

    /** Client side. */
    public IncineratorMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainerData(DATA_COUNT), null);
    }

    public IncineratorMenu(int id, Inventory inventory, ContainerData data, @Nullable IncineratorBlockEntity incinerator) {
        super(ModMenus.INCINERATOR.get(), id, data, incinerator);
        addPlayerSlots(inventory, PLAYER_TOP);
    }

    @Override
    protected boolean accepts(ItemStack stack) {
        return FuelValue.of(stack) > 0;
    }

    public int carbonDioxide() {
        return combine(0, 5);
    }

    public int energy() {
        return combine(6, 7);
    }

    public int energyPerTick() {
        return combine(3, 4);
    }

    public IncineratorBlockEntity.Status status() {
        IncineratorBlockEntity.Status[] values = IncineratorBlockEntity.Status.values();
        return values[Math.clamp(data.get(2), 0, values.length - 1)];
    }
}
