package biogenic.client;

import biogenic.Biogenic;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModFluids;
import biogenic.registry.ModMenus;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = Biogenic.MOD_ID, value = Dist.CLIENT)
public final class BiogenicClient {
    static final ModelResourceLocation WHEEL_MODEL =
            ModelResourceLocation.standalone(Biogenic.id("block/flywheel_wheel"));

    @SubscribeEvent
    static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.DIGESTER.get(), DigesterScreen::new);
        event.register(ModMenus.POWER_PLANT.get(), PowerPlantScreen::new);
        event.register(ModMenus.SCANNER.get(), ScannerScreen::new);
        event.register(ModMenus.COLLECTOR.get(), CollectorScreen::new);
        event.register(ModMenus.SHREDDER.get(), ShredderScreen::new);
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.DIGESTER.get(), DigesterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.POWER_PLANT.get(), ControllerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FLYWHEEL.get(), FlywheelRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CONVEYOR.get(), BeltRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SCANNER.get(), BeltRenderer::new);
    }

    @SubscribeEvent
    static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(WHEEL_MODEL);
    }

    @SubscribeEvent
    static void registerExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            private static final ResourceLocation TEXTURE = Biogenic.id("block/biogas");

            @Override
            public ResourceLocation getStillTexture() {
                return TEXTURE;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return TEXTURE;
            }
        }, ModFluids.BIOGAS_TYPE.get());
    }

    private BiogenicClient() {
    }
}
