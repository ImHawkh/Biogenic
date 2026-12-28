package biogenic.registry;

import biogenic.Biogenic;
import biogenic.Config;
import biogenic.InfoSource;
import biogenic.Tier;
import biogenic.item.CompostItem;
import biogenic.item.UpgradeItem;
import biogenic.item.WrenchItem;
import biogenic.machine.Metal;
import biogenic.storage.StorageItem;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Biogenic.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Biogenic.MOD_ID);

    static {
        ModBlocks.renameTiers(ITEMS);
        for (DeferredBlock<?> block : List.of(ModBlocks.DIGESTER_CONTROLLER, ModBlocks.POWER_PLANT_CONTROLLER,
                ModBlocks.INCINERATOR_CONTROLLER, ModBlocks.FLYWHEEL, ModBlocks.PLANT_CASING, ModBlocks.PLANT_GLASS)) {
            ITEMS.registerSimpleBlockItem(block);
        }
        for (Map<Tier, ? extends DeferredBlock<?>> family : List.of(ModBlocks.ITEM_PORTS, ModBlocks.GAS_PORTS,
                ModBlocks.ENERGY_PORTS, ModBlocks.GAS_PIPES, ModBlocks.POWER_CABLES)) {
            family.values().forEach(ITEMS::registerSimpleBlockItem);
        }
        for (DeferredBlock<?> block : List.of(ModBlocks.CONVEYOR_BELT, ModBlocks.WASTE_SCANNER,
                ModBlocks.WASTE_COLLECTOR, ModBlocks.SHREDDER, ModBlocks.DISMANTLER, ModBlocks.METAL_RECYCLER, ModBlocks.DIAMOND_PRESS,
                ModBlocks.GROWTH_CHAMBER)) {
            ITEMS.registerSimpleBlockItem(block);
        }
        ITEMS.registerItem("gas_tank", properties -> new StorageItem(ModBlocks.GAS_TANK.get(), Config.TANK_CAPACITY::get,
                properties, new StorageItem.Content(ModComponents.GAS, InfoSource::gas, 0x86CF35),
                new StorageItem.Content(ModComponents.CARBON_DIOXIDE, InfoSource::carbonDioxide, 0x9FB4C4)));
        ITEMS.registerItem("battery", properties -> new StorageItem(ModBlocks.BATTERY.get(), Config.BATTERY_CAPACITY::get,
                properties, new StorageItem.Content(ModComponents.ENERGY, InfoSource::energy, 0xD8382A)));
    }

    public static final DeferredItem<WrenchItem> WRENCH =
            ITEMS.registerItem("wrench", WrenchItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> GEAR = ITEMS.registerSimpleItem("gear");
    public static final DeferredItem<Item> CIRCUIT = ITEMS.registerSimpleItem("circuit");
    public static final DeferredItem<Item> MOTOR = ITEMS.registerSimpleItem("motor");
    public static final DeferredItem<CompostItem> COMPOST = ITEMS.registerItem("compost", CompostItem::new);

    public static final DeferredItem<UpgradeItem> ADVANCED_UPGRADE =
            ITEMS.registerItem("advanced_upgrade", properties -> new UpgradeItem(Tier.ADVANCED, properties));
    public static final DeferredItem<UpgradeItem> ELITE_UPGRADE =
            ITEMS.registerItem("elite_upgrade", properties -> new UpgradeItem(Tier.ELITE, properties));

    public static final DeferredItem<Item> ROUGH_DIAMOND = ITEMS.registerSimpleItem("rough_diamond");
    public static final DeferredItem<Item> SHREDDED_WASTE = ITEMS.registerSimpleItem("shredded_waste");
    public static final Map<Metal, DeferredItem<Item>> SCRAPS = new EnumMap<>(Metal.class);

    static {
        for (Metal metal : Metal.values()) {
            SCRAPS.put(metal, ITEMS.registerSimpleItem(metal.getSerializedName() + "_scrap"));
        }
        for (String tier : List.of("advanced", "elite")) {
            ITEMS.addAlias(Biogenic.id(tier + "_shredder_upgrade"), Biogenic.id(tier + "_upgrade"));
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.biogenic"))
                    .icon(() -> ModBlocks.DIGESTER_CONTROLLER.toStack())
                    .displayItems((parameters, output) ->
                            ITEMS.getEntries().forEach(entry -> output.accept(entry.get())))
                    .build());

    private ModItems() {
    }
}
