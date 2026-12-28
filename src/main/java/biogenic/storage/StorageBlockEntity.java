package biogenic.storage;

import biogenic.InfoSource;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Holds an amount of something and pushes it out of the front. Broken storages keep their contents. */
public abstract class StorageBlockEntity extends BlockEntity implements InfoSource {
    private static final String AMOUNT = "Amount";
    private static final int SHOW_INTERVAL = 10;

    private int amount;
    private int signal = -1;

    protected StorageBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public abstract int capacity();

    protected abstract DataComponentType<Integer> component();

    /** Offers the amount to the block in front and returns how much it took. */
    protected abstract int push(int amount, BlockPos target, Direction side);

    protected abstract Component text();

    public int amount() {
        return amount;
    }

    /** How full the storage is, from 0 to the given number. Only a really empty one returns 0. */
    int share(int steps) {
        return share(amount, capacity(), steps);
    }

    static int share(int amount, int capacity, int steps) {
        return amount <= 0 ? 0 : Math.clamp((long) amount * steps / capacity, 1, steps);
    }

    public int insert(int offered, boolean simulate) {
        int moved = Math.clamp((long) capacity() - amount, 0, Math.max(offered, 0));
        change(moved, simulate);
        return moved;
    }

    public int extract(int wanted, boolean simulate) {
        int moved = Math.clamp(wanted, 0, amount);
        change(-moved, simulate);
        return moved;
    }

    private void change(int difference, boolean simulate) {
        if (difference != 0 && !simulate) {
            amount += difference;
            setChunkDirty();
        }
    }

    /** Without telling the neighbors every tick, comparators are updated in {@link #serverTick}. */
    private void setChunkDirty() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    protected Direction front() {
        return getBlockState().getValue(StorageBlock.FACING);
    }

    protected boolean gives(@Nullable Direction side) {
        return side == null || side == front();
    }

    protected boolean takes(@Nullable Direction side) {
        return side != front();
    }

    /** The state that matches the contents. */
    protected BlockState shown(BlockState state) {
        return state.setValue(StorageBlock.FILL, share(StorageBlock.MAX_FILL));
    }

    void serverTick() {
        BlockPos target = worldPosition.relative(front());
        if (amount > 0 && level.isLoaded(target)) {
            extract(push(amount, target, front().getOpposite()), false);
        }
        if (level.getGameTime() % SHOW_INTERVAL == 0) {
            BlockState shown = shown(getBlockState());
            if (getBlockState() != shown) {
                level.setBlock(worldPosition, shown, Block.UPDATE_CLIENTS);
            }
            if (signal != share(15)) {
                signal = share(15);
                level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            }
        }
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        lines.accept(text());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(AMOUNT, amount);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        amount = Math.max(tag.getInt(AMOUNT), 0);
    }

    // Empty storages carry nothing, so they still stack with new ones.
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (amount > 0) {
            components.set(component(), amount);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        amount = Math.max(components.getOrDefault(component(), 0), 0);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove(AMOUNT);
    }
}
