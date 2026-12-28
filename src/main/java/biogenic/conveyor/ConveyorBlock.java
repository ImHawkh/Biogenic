package biogenic.conveyor;

import com.mojang.serialization.MapCodec;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Turns, climbs and descends on its own, depending on the belts around it. The lower belt of a step is the slope. */
public class ConveyorBlock extends BeltBlock {
    public static final EnumProperty<Shape> SHAPE = EnumProperty.create("shape", Shape.class);
    private static final MapCodec<ConveyorBlock> CODEC = simpleCodec(ConveyorBlock::new);
    /** Indexed by the direction in which the slope rises. */
    private static final VoxelShape[] SLOPES = new VoxelShape[4];

    static {
        for (Direction rise : Direction.Plane.HORIZONTAL) {
            VoxelShape shape = Shapes.empty();
            for (int step = 0; step < 16; step += 4) {
                int height = Math.min(16, 6 + step);
                shape = Shapes.or(shape, switch (rise) {
                    case NORTH -> Block.box(0, step, 12 - step, 16, height, 16 - step);
                    case SOUTH -> Block.box(0, step, step, 16, height, step + 4);
                    case WEST -> Block.box(12 - step, step, 0, 16 - step, height, 16);
                    default -> Block.box(step, step, 0, step + 4, height, 16);
                });
            }
            SLOPES[rise.get2DDataValue()] = shape;
        }
    }

    /** The curves are named after the side the stacks come from. */
    public enum Shape implements StringRepresentable {
        STRAIGHT, LEFT, RIGHT, UP, DOWN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public ConveyorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(SHAPE, Shape.STRAIGHT));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SHAPE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return refreshed(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
    }

    public static Shape shapeOf(BlockState state) {
        return state.hasProperty(SHAPE) ? state.getValue(SHAPE) : Shape.STRAIGHT;
    }

    @Override
    boolean takes(BlockState state, Direction direction) {
        return direction != state.getValue(FACING).getOpposite();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        return switch (state.getValue(SHAPE)) {
            case UP -> SLOPES[facing.get2DDataValue()];
            case DOWN -> SLOPES[facing.getOpposite().get2DDataValue()];
            default -> super.getShape(state, level, pos, context);
        };
    }

    @Override
    protected Vec3 pull(BlockState state, BlockPos pos, Vec3 where) {
        Vec3 front = super.pull(state, pos, where);
        Shape shape = state.getValue(SHAPE);
        if (shape != Shape.LEFT && shape != Shape.RIGHT) {
            return front;
        }
        // Around the corner between both open ends.
        Side start = shape == Shape.LEFT ? Side.LEFT : Side.RIGHT;
        Vec3 side = Vec3.atLowerCornerOf(start.direction(state.getValue(FACING)).getNormal());
        Vec3 way = where.subtract(Vec3.atCenterOf(pos).add(front.scale(0.5)).add(side.scale(0.5))).multiply(1, 0, 1).normalize();
        return front.scale(-way.dot(side)).add(side.scale(way.dot(front)));
    }

    // --- Shapes only depend on where the belts around face, so the order of updates does not matter. ---

    @Override
    BlockState refreshed(BlockState state, Level level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        boolean left = isFed(level, pos, Side.LEFT.direction(facing));
        boolean right = isFed(level, pos, Side.RIGHT.direction(facing));
        Shape shape = climbs(level, pos, facing) ? Shape.UP
                : descends(level, pos, facing) ? Shape.DOWN
                : left == right || isFed(level, pos, Side.BACK.direction(facing)) ? Shape.STRAIGHT
                : left ? Shape.LEFT : Shape.RIGHT;
        return state.setValue(SHAPE, shape);
    }

    private static boolean takes(Level level, BlockPos pos, Direction direction) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof BeltBlock belt && belt.takes(state, direction);
    }

    /** Whether stacks can go straight on, either to a belt or into an inventory. */
    private static boolean hasTarget(Level level, BlockPos target, Direction direction) {
        return takes(level, target, direction)
                || level.getCapability(Capabilities.ItemHandler.BLOCK, target, direction.getOpposite()) != null;
    }

    private static boolean climbs(Level level, BlockPos pos, Direction facing) {
        BlockPos front = pos.relative(facing);
        return takes(level, front.above(), facing) && !hasTarget(level, front, facing);
    }

    private static boolean descends(Level level, BlockPos pos, Direction facing) {
        BlockPos source = pos.relative(facing.getOpposite()).above();
        if (!level.isLoaded(source)) {
            return false;
        }
        BlockState state = level.getBlockState(source);
        return state.getBlock() instanceof BeltBlock belt && belt.gives(state, facing)
                && !(belt instanceof ConveyorBlock && climbs(level, source, facing))
                && !hasTarget(level, pos.above(), facing) && !isFed(level, pos, facing.getOpposite());
    }

    /** Whether the belt at the given place leads down in the given direction. */
    static boolean falls(Level level, BlockPos pos, Direction direction) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof ConveyorBlock && state.getValue(FACING) == direction
                && !climbs(level, pos, direction) && descends(level, pos, direction);
    }

    private static boolean isFed(Level level, BlockPos pos, Direction side) {
        Direction direction = side.getOpposite();
        BlockPos source = pos.relative(side);
        if (!level.isLoaded(source)) {
            return false;
        }
        BlockState state = level.getBlockState(source);
        if (state.getBlock() instanceof BeltBlock belt && belt.gives(state, direction)) {
            return true;
        }
        BlockState below = level.getBlockState(source.below());
        return below.getBlock() instanceof ConveyorBlock && below.getValue(FACING) == direction
                && climbs(level, source.below(), direction);
    }

    /** Belts also look one or two blocks up and down, so normal neighbor updates are not enough. */
    static void refreshAround(Level level, BlockPos center) {
        for (int y = -2; y <= 1; y++) {
            refresh(level, center.above(y));
            if (y > -2) {
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    refresh(level, center.relative(direction).above(y));
                }
            }
        }
    }

    private static void refresh(Level level, BlockPos pos) {
        if (level.isLoaded(pos)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof BeltBlock belt) {
                BlockState shaped = belt.refreshed(state, level, pos);
                if (shaped != state) {
                    level.setBlock(pos, shaped, UPDATE_CLIENTS);
                }
            }
        }
    }
}
