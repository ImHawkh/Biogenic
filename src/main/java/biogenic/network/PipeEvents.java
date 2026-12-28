package biogenic.network;

import biogenic.Biogenic;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid = Biogenic.MOD_ID)
final class PipeEvents {
    @SubscribeEvent
    static void levelUnloaded(LevelEvent.Unload event) {
        PipeNetwork.forget(event.getLevel());
    }

    private PipeEvents() {
    }
}
