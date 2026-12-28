package biogenic.multiblock;

import biogenic.client.MachineSounds;
import biogenic.registry.ModSounds;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class PowerPlantControllerBlock extends ControllerBlock {
    private static final MapCodec<PowerPlantControllerBlock> CODEC = simpleCodec(PowerPlantControllerBlock::new);

    public PowerPlantControllerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    // One sound for the whole plant, no matter how many flywheels it has.
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? (tickLevel, pos, tickState, blockEntity) -> {
            if (tickState.getValue(LIT)) {
                MachineSounds.loop(blockEntity, ModSounds.POWER_PLANT.get(), 1);
            }
        } : super.getTicker(level, state, type);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PowerPlantBlockEntity(pos, state);
    }
}
