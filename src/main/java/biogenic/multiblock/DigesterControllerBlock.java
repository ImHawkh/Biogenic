package biogenic.multiblock;

import biogenic.registry.ModSounds;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class DigesterControllerBlock extends ControllerBlock {
    private static final MapCodec<DigesterControllerBlock> CODEC = simpleCodec(DigesterControllerBlock::new);

    public DigesterControllerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && random.nextInt(6) == 0) {
            level.playLocalSound(pos, ModSounds.DIGESTER.get(), SoundSource.BLOCKS, 1, 0.9F + random.nextFloat() * 0.3F, false);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DigesterBlockEntity(pos, state);
    }
}
