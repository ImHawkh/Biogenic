package biogenic.registry;

import biogenic.Biogenic;
import biogenic.machine.DiamondPressBlockEntity;
import biogenic.machine.GrowthChamberBlockEntity;
import biogenic.machine.MetalBlockEntity;
import biogenic.machine.ShredderBlockEntity;
import biogenic.menu.CollectorMenu;
import biogenic.menu.DigesterMenu;
import biogenic.menu.IncineratorMenu;
import biogenic.menu.MachineMenu;
import biogenic.menu.PowerPlantMenu;
import biogenic.menu.ScannerMenu;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Biogenic.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<DigesterMenu>> DIGESTER =
            MENUS.register("digester", () -> new MenuType<>(DigesterMenu::new, FeatureFlags.VANILLA_SET));
    public static final DeferredHolder<MenuType<?>, MenuType<IncineratorMenu>> INCINERATOR =
            MENUS.register("incinerator", () -> new MenuType<>(IncineratorMenu::new, FeatureFlags.VANILLA_SET));
    public static final DeferredHolder<MenuType<?>, MenuType<PowerPlantMenu>> POWER_PLANT =
            MENUS.register("power_plant", () -> new MenuType<>(PowerPlantMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredHolder<MenuType<?>, MenuType<ScannerMenu>> SCANNER =
            MENUS.register("scanner", () -> new MenuType<>(ScannerMenu::new, FeatureFlags.VANILLA_SET));
    public static final DeferredHolder<MenuType<?>, MenuType<CollectorMenu>> COLLECTOR =
            MENUS.register("collector", () -> new MenuType<>(CollectorMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> SHREDDER = machine("shredder", ShredderBlockEntity::isShreddable);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> DISMANTLER = machine("dismantler", MetalBlockEntity::isDismantled);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> METAL_RECYCLER = machine("metal_recycler", MetalBlockEntity::isRecycled);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> DIAMOND_PRESS = machine("diamond_press", DiamondPressBlockEntity::isPressed);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> GROWTH_CHAMBER = machine("growth_chamber", GrowthChamberBlockEntity::isGrown);

    private static DeferredHolder<MenuType<?>, MenuType<MachineMenu>> machine(String name, Predicate<ItemStack> accepted) {
        // The type is only known after it was registered.
        MenuType<?>[] type = new MenuType<?>[1];
        return MENUS.register(name, () -> {
            MenuType<MachineMenu> created = new MenuType<>((id, inventory) -> new MachineMenu(type[0], id, inventory, accepted), FeatureFlags.VANILLA_SET);
            type[0] = created;
            return created;
        });
    }

    private ModMenus() {
    }
}
