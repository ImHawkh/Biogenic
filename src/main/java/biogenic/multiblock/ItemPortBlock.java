package biogenic.multiblock;

import biogenic.Tier;
import biogenic.Transport;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Takes trash in or gives compost out. A wrench switches between both. */
public class ItemPortBlock extends PortBlock {
    public static final BooleanProperty OUTPUT = BooleanProperty.create("output");

    public ItemPortBlock(Tier tier, Properties properties) {
        super(Transport.ITEMS, tier, properties);
        registerDefaultState(defaultBlockState().setValue(OUTPUT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new ItemPortBlock(tier(), properties));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OUTPUT);
    }
}
