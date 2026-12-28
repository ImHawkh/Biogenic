package biogenic.machine;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A machine that also needs one kind of gas. */
public abstract class GasMachineBlockEntity extends MachineBlockEntity {
    private final IFluidHandler gasInput = new GasInput();
    private final String savedAs;
    private int gas;

    protected GasMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, String savedAs) {
        super(type, pos, state);
        this.savedAs = savedAs;
    }

    public abstract Fluid fluid();

    /** Gas in mB that fits in. */
    protected abstract int capacity();

    protected abstract Component gasText(long amount, long capacity);

    /** Swaps the items of the prepared work for its products. Returns false and changes nothing if there is no room. */
    protected abstract boolean finishItems(boolean simulate);

    public IFluidHandler gasInput() {
        return gasInput;
    }

    @Override
    protected int gas() {
        return gas;
    }

    @Override
    protected final boolean finish(boolean simulate) {
        if (!finishItems(simulate)) {
            return false;
        }
        if (!simulate) {
            gas -= gasNeeded();
        }
        return true;
    }

    protected int inputCount() {
        int count = 0;
        for (int slot = 0; slot < INPUTS; slot++) {
            count += items().getStackInSlot(slot).getCount();
        }
        return count;
    }

    protected void useInput(int count) {
        for (int slot = 0; slot < INPUTS && count > 0; slot++) {
            count -= items().extractItem(slot, count, false).getCount();
        }
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        super.addInfo(lines);
        lines.accept(gasText(gas, capacity()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(savedAs, gas);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        gas = Math.max(tag.getInt(savedAs), 0);
    }

    /** Takes gas on all sides and gives none back. */
    private class GasInput implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return gas == 0 ? FluidStack.EMPTY : new FluidStack(fluid(), gas);
        }

        @Override
        public int getTankCapacity(int tank) {
            return capacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.is(fluid());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (isRemoved() || !isFluidValid(0, resource)) {
                return 0;
            }
            int filled = Math.clamp(capacity() - gas, 0, resource.getAmount());
            if (action.execute() && filled > 0) {
                gas += filled;
                level.blockEntityChanged(worldPosition);
            }
            return filled;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }
}
