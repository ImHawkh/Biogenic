package biogenic.menu;

import biogenic.conveyor.CollectorBlockEntity;
import biogenic.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class CollectorMenu extends AbstractContainerMenu {
    public static final int DATA_COUNT = 2;
    public static final int BUTTON_LESS = 0;
    public static final int BUTTON_MORE = 1;

    private final ContainerData data;
    /** Only known on the server. */
    @Nullable
    private final CollectorBlockEntity collector;

    public CollectorMenu(int id, Inventory inventory) {
        this(id, new SimpleContainerData(DATA_COUNT), null);
    }

    public CollectorMenu(int id, ContainerData data, @Nullable CollectorBlockEntity collector) {
        super(ModMenus.COLLECTOR.get(), id);
        this.data = data;
        this.collector = collector;
        addDataSlots(data);
    }

    public int range() {
        return data.get(0);
    }

    public int maxRange() {
        return data.get(1);
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (collector == null || button != BUTTON_LESS && button != BUTTON_MORE) {
            return false;
        }
        collector.setRange(collector.range() + (button == BUTTON_MORE ? 1 : -1));
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return collector == null || Container.stillValidBlockEntity(collector, player);
    }
}
