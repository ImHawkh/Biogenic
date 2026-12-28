package biogenic;

import biogenic.conveyor.BeltUpdate;
import biogenic.machine.MetalValue;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModComponents;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.registry.ModMenus;
import biogenic.registry.ModSounds;
import biogenic.registry.ModTriggers;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(Biogenic.MOD_ID)
public final class Biogenic {
    public static final String MOD_ID = "biogenic";

    public Biogenic(IEventBus modBus, ModContainer container) {
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModItems.TABS.register(modBus);
        ModFluids.FLUID_TYPES.register(modBus);
        ModFluids.FLUIDS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModComponents.COMPONENTS.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModTriggers.TRIGGERS.register(modBus);

        modBus.addListener(ModBlockEntities::registerCapabilities);
        modBus.addListener(GasValue::registerDataMap);
        modBus.addListener(FuelValue::registerDataMap);
        modBus.addListener(MetalValue::registerDataMap);
        modBus.addListener(BeltUpdate::register);

        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
