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

public class IncineratorControllerBlock extends ControllerBlock {
    private static final MapCodec<IncineratorControllerBlock> CODEC = simpleCodec(IncineratorControllerBlock::new);

    public IncineratorControllerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? (tickLevel, pos, tickState, blockEntity) -> {
            if (tickState.getValue(LIT)) {
                MachineSounds.loop(blockEntity, ModSounds.INCINERATOR.get(), 1);
            }
        } : super.getTicker(level, state, type);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new IncineratorBlockEntity(pos, state);
    }
}
