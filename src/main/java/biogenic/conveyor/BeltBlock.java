package biogenic.conveyor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Shared by everything that carries stacks. Facing is the direction of movement, a redstone signal stops the belt. */
public abstract class BeltBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** Pickup delay of items that are only for show. */
    private static final short NEVER = 32767;
    /** Friction on the ground turns this into the 0.1 blocks per tick of the belt. */
    private static final double PULL = 0.1 * (1 - 0.546) / 0.546;
    private static final VoxelShape FLAT = Block.box(0, 0, 0, 16, 4, 16);

    protected BeltBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection())
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    /** Whether stacks may leave this belt in the given direction. */
    boolean gives(BlockState state, Direction direction) {
        return direction == state.getValue(FACING);
    }

    /** Whether something moving in the given direction can enter this belt. */
    boolean takes(BlockState state, Direction direction) {
        return direction == state.getValue(FACING);
    }

    /** Which way the belt pulls whoever stands on it. Not longer than 1. */
    protected Vec3 pull(BlockState state, BlockPos pos, Vec3 where) {
        return Vec3.atLowerCornerOf(state.getValue(FACING).getNormal());
    }

    // Loose items stay where they are until the belt has room for them.
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        // Players move on their own client, everything else on the server.
        if (!state.getValue(POWERED) && entity instanceof LivingEntity && entity.isControlledByLocalInstance()) {
            entity.setDeltaMovement(entity.getDeltaMovement().add(pull(state, pos, entity.position()).scale(PULL)));
        }
        super.stepOn(level, pos, state, entity);
    }

    /** Called after every change next to the belt. */
    BlockState refreshed(BlockState state, Level level, BlockPos pos) {
        return state;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FLAT;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConveyorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (blockEntity instanceof ConveyorBlockEntity belt) {
                belt.tick();
            }
        };
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, block, from, moved);
        if (!level.isClientSide) {
            BlockState changed = refreshed(state.setValue(POWERED, level.hasNeighborSignal(pos)), level, pos);
            if (changed != state) {
                level.setBlock(pos, changed, UPDATE_CLIENTS);
            }
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && turned(state, oldState)) {
            level.invalidateCapabilities(pos);
            ConveyorBlock.refreshAround(level, pos);
        }
    }

    /** Powering a belt on or off changes nothing for its neighbors. */
    private static boolean turned(BlockState state, BlockState oldState) {
        return !oldState.is(state.getBlock()) || oldState.getValue(FACING) != state.getValue(FACING);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ConveyorBlockEntity belt) {
            belt.dropAll();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            ConveyorBlock.refreshAround(level, pos);
        }
    }

    /** Items that a player just dropped may ride along at once, but not those that nobody is meant to pick up. */
    private static boolean mayTake(ItemEntity item) {
        if (!item.hasPickUpDelay()) {
            return true;
        }
        CompoundTag tag = new CompoundTag();
        item.addAdditionalSaveData(tag);
        return tag.getShort("PickupDelay") != NEVER;
    }

    // Loose items that fall on the belt ride along.
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide && entity instanceof ItemEntity item && item.isAlive() && mayTake(item)
                && level.getBlockEntity(pos) instanceof ConveyorBlockEntity belt) {
            belt.pickUp(item);
        }
    }

    // An empty hand takes the first stack.
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !(level.getBlockEntity(pos) instanceof ConveyorBlockEntity belt)
                || belt.items().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.getInventory().placeItemBackInInventory(belt.takeFirst());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
