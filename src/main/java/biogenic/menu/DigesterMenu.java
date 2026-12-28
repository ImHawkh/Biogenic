package biogenic.menu;

import biogenic.GasValue;
import biogenic.multiblock.DigesterBlockEntity;
import biogenic.registry.ModMenus;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class DigesterMenu extends HollowPlantMenu {
    public static final int DATA_COUNT = 8;
    public static final int BUTTON_DESTROY_GAS = 0;
    public static final int BUTTON_DESTROY_COMPOST = 1;

    @Nullable
    private final DigesterBlockEntity digester;

    /** Client side. */
    public DigesterMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainerData(DATA_COUNT), new ItemStackHandler(DigesterBlockEntity.COMPOST_SLOTS), null);
    }

    public DigesterMenu(int id, Inventory inventory, ContainerData data, IItemHandler compost,
                        @Nullable DigesterBlockEntity digester) {
        super(ModMenus.DIGESTER.get(), id, data, digester);
        this.digester = digester;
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

    @Override
    protected boolean accepts(ItemStack stack) {
        return GasValue.of(stack) > 0;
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

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (digester == null || id >= BUTTON_SCROLL) {
            return super.clickMenuButton(player, id);
        }
        if (id == BUTTON_DESTROY_GAS) {
            digester.toggleDestroyGas();
        } else if (id == BUTTON_DESTROY_COMPOST) {
            digester.toggleDestroyCompost();
        }
        return true;
    }
}
