package biogenic.test;

import biogenic.Biogenic;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;

/** Lets target blocks act like a machine of another mod. Development only, not part of the released jar. */
@EventBusSubscriber(modid = Biogenic.MOD_ID)
public final class TestEnergySink {
    private static final Map<BlockPos, EnergyStorage> SINKS = new ConcurrentHashMap<>();

    static EnergyStorage at(BlockPos pos) {
        return SINKS.computeIfAbsent(pos.immutable(), key -> new EnergyStorage(10_000_000));
    }

    @SubscribeEvent
    static void register(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.EnergyStorage.BLOCK,
                (level, pos, state, blockEntity, side) -> at(pos), Blocks.TARGET);
    }

    private TestEnergySink() {
    }
}
