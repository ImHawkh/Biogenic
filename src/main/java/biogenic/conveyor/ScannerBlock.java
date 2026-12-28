package biogenic.conveyor;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Belt with an arch that sends stacks left, forward or right. */
public class ScannerBlock extends BeltBlock {
    private static final MapCodec<ScannerBlock> CODEC = simpleCodec(ScannerBlock::new);
    private static final VoxelShape BELT = Block.box(0, 0, 0, 16, 4, 16);
    private static final VoxelShape NORTH = Shapes.or(BELT, Block.box(0, 0, 11, 2, 16, 15),
            Block.box(14, 0, 11, 16, 16, 15), Block.box(0, 12, 11, 16, 16, 15));
    private static final VoxelShape SOUTH = Shapes.or(BELT, Block.box(0, 0, 1, 2, 16, 5),
            Block.box(14, 0, 1, 16, 16, 5), Block.box(0, 12, 1, 16, 16, 5));
    private static final VoxelShape WEST = Shapes.or(BELT, Block.box(11, 0, 0, 15, 16, 2),
            Block.box(11, 0, 14, 15, 16, 16), Block.box(11, 12, 0, 15, 16, 16));
    private static final VoxelShape EAST = Shapes.or(BELT, Block.box(1, 0, 0, 5, 16, 2),
            Block.box(1, 0, 14, 5, 16, 16), Block.box(1, 12, 0, 5, 16, 16));

    /** Sides without a belt or inventory get a rail. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty FRONT = BooleanProperty.create("front");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");

    public ScannerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LEFT, false).setValue(FRONT, false).setValue(RIGHT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LEFT, FRONT, RIGHT);
    }

    // Whoever stands on top of the arch does not touch the belt.
    @Override
    protected Vec3 pull(BlockState state, BlockPos pos, Vec3 where) {
        return where.y > pos.getY() + 0.5 ? Vec3.ZERO : super.pull(state, pos, where);
    }

    @Override
    BlockState refreshed(BlockState state, Level level, BlockPos pos) {
        return state.setValue(LEFT, isOpen(state, level, pos, Side.LEFT)).setValue(FRONT, isOpen(state, level, pos, Side.FRONT))
                .setValue(RIGHT, isOpen(state, level, pos, Side.RIGHT));
    }

    private static boolean isOpen(BlockState state, Level level, BlockPos pos, Side side) {
        Direction direction = side.direction(state.getValue(FACING));
        BlockPos target = pos.relative(direction);
        if (!level.isLoaded(target)) {
            return state.getValue(side == Side.LEFT ? LEFT : side == Side.FRONT ? FRONT : RIGHT);
        }
        BlockState next = level.getBlockState(target);
        if (next.getBlock() instanceof BeltBlock belt) {
            return belt.takes(next, direction);
        }
        return ConveyorBlock.falls(level, target.below(), direction)
                || level.getCapability(Capabilities.ItemHandler.BLOCK, target, direction.getOpposite()) != null;
    }

    @Override
    boolean gives(BlockState state, Direction direction) {
        return direction != state.getValue(FACING).getOpposite();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ScannerBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof ScannerBlockEntity scanner) {
            serverPlayer.openMenu(scanner);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // A direct redstone signal would stop the belts that have to clear the way, so only comparators can see it.
    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ScannerBlockEntity scanner && scanner.isBlocked() ? 15 : 0;
    }
}
