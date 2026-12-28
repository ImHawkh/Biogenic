package biogenic.storage;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Also shows which gas is inside. */
public class GasTankBlock extends StorageBlock {
    public static final BooleanProperty CARBON_DIOXIDE = BooleanProperty.create("carbon_dioxide");

    public GasTankBlock(Properties properties) {
        super(GasTankBlockEntity::new, properties);
        registerDefaultState(defaultBlockState().setValue(CARBON_DIOXIDE, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(GasTankBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CARBON_DIOXIDE);
    }
}
