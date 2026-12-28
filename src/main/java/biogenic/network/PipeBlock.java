package biogenic.network;

import biogenic.Config;
import biogenic.Tier;
import biogenic.Transport;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Gas pipe or power cable. Connects to its own kind and to everything that can store its content. */
public class PipeBlock extends net.minecraft.world.level.block.PipeBlock implements EntityBlock {
    private final Transport transport;
    private final Tier tier;

    public PipeBlock(Transport transport, Tier tier, Properties properties) {
        super(tier.thickness() / 32F, properties);
        this.transport = transport;
        this.tier = tier;
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(direction), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected MapCodec<? extends net.minecraft.world.level.block.PipeBlock> codec() {
        return simpleCodec(properties -> new PipeBlock(transport, tier, properties));
    }

    public Transport transport() {
        return transport;
    }

    public Tier tier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        // The limits are only known inside of a world.
        if (Config.SPEC.isLoaded()) {
            lines.add(transport.limitText(transport.limit(tier)).copy().withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PipeBlockEntity(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withConnections(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    // Commands and other mods place blocks without asking for a placement state.
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !oldState.is(this)) {
            BlockState connected = withConnections(state, level, pos);
            if (connected != state) {
                level.setBlock(pos, connected, UPDATE_ALL);
            }
        }
    }

    private BlockState withConnections(BlockState state, Level level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(direction), connects(level, pos.relative(direction), direction));
        }
        return state;
    }

    private boolean connects(Level level, BlockPos neighbor, Direction direction) {
        return level.getBlockState(neighbor).is(this)
                || level.getCapability(PipeNetwork.capabilityOf(transport), neighbor, direction.getOpposite()) != null;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        if (level instanceof Level realLevel && !realLevel.isClientSide) {
            return state.setValue(PROPERTY_BY_DIRECTION.get(direction), connects(realLevel, neighborPos, direction));
        }
        return state;
    }
}
