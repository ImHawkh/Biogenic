package biogenic.multiblock;

import biogenic.Biogenic;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Knows all loaded controllers, so a changed block can make nearby ones check their structure right away. */
@EventBusSubscriber(modid = Biogenic.MOD_ID)
final class ControllerTracker {
    private static final int RANGE = 14;
    private static final Map<Level, Set<ControllerBlockEntity>> CONTROLLERS = new HashMap<>();

    static void add(ControllerBlockEntity controller) {
        if (controller.getLevel() != null && !controller.getLevel().isClientSide) {
            CONTROLLERS.computeIfAbsent(controller.getLevel(), level -> new HashSet<>()).add(controller);
        }
    }

    static void remove(ControllerBlockEntity controller) {
        Set<ControllerBlockEntity> loaded = CONTROLLERS.get(controller.getLevel());
        if (loaded != null) {
            loaded.remove(controller);
        }
    }

    static void blockChanged(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }
        for (ControllerBlockEntity controller : CONTROLLERS.getOrDefault(level, Set.of())) {
            if (controller.getBlockPos().closerThan(pos, RANGE)) {
                controller.requestCheck();
            }
        }
    }

    @SubscribeEvent
    static void levelUnloaded(LevelEvent.Unload event) {
        CONTROLLERS.remove(event.getLevel());
    }

    private ControllerTracker() {
    }
}
