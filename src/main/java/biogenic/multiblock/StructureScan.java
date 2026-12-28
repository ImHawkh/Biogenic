package biogenic.multiblock;

import biogenic.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Result of a structure check.
 *
 * @param min   lowest corner of the plant
 * @param max   highest corner of the plant
 * @param size  how much the plant can do: hollow blocks of a digester, flywheels times depth of a power plant
 * @param ports all port and flywheel positions
 */
record StructureScan(@Nullable Problem problem, BlockPos min, BlockPos max, int size, List<BlockPos> ports) {
    record Problem(BlockPos pos, Component message) {
    }

    static StructureScan failed(BlockPos pos, Component message) {
        return new StructureScan(new Problem(pos.immutable(), message), pos, pos, 0, List.of());
    }

    static Component message(String key, Object... args) {
        return Component.translatable("message.biogenic." + key, args);
    }

    /** Describes why a position is not a wall block. */
    static Component wrongBlock(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.canBeReplaced() ? message("missing_casing")
                : message("wrong_block", state.getBlock().getName());
    }

    static boolean isWall(BlockState state) {
        return state.is(ModBlocks.PLANT_CASING) || state.is(ModBlocks.PLANT_GLASS);
    }
}
