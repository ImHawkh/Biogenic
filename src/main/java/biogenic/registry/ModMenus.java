package biogenic.registry;

import biogenic.Biogenic;
import biogenic.menu.CollectorMenu;
import biogenic.menu.DigesterMenu;
import biogenic.menu.PowerPlantMenu;
import biogenic.menu.ScannerMenu;
import biogenic.menu.ShredderMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Biogenic.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<DigesterMenu>> DIGESTER =
            MENUS.register("digester", () -> new MenuType<>(DigesterMenu::new, FeatureFlags.VANILLA_SET));
    public static final DeferredHolder<MenuType<?>, MenuType<PowerPlantMenu>> POWER_PLANT =
            MENUS.register("power_plant", () -> new MenuType<>(PowerPlantMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredHolder<MenuType<?>, MenuType<ScannerMenu>> SCANNER =
            MENUS.register("scanner", () -> new MenuType<>(ScannerMenu::new, FeatureFlags.VANILLA_SET));
    public static final DeferredHolder<MenuType<?>, MenuType<CollectorMenu>> COLLECTOR =
            MENUS.register("collector", () -> new MenuType<>(CollectorMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredHolder<MenuType<?>, MenuType<ShredderMenu>> SHREDDER =
            MENUS.register("shredder", () -> new MenuType<>(ShredderMenu::new, FeatureFlags.VANILLA_SET));

    private ModMenus() {
    }
}
