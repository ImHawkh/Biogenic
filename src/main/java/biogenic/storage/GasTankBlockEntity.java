package biogenic.storage;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModComponents;
import biogenic.registry.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

public class GasTankBlockEntity extends StorageBlockEntity {
    public GasTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GAS_TANK.get(), pos, state);
    }

    @Override
    public int capacity() {
        return Config.TANK_CAPACITY.get();
    }

    @Override
    protected DataComponentType<Integer> component() {
        return ModComponents.GAS.get();
    }

    @Override
    protected int push(int amount, BlockPos target, Direction side) {
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, target, side);
        return handler == null ? 0 : handler.fill(biogas(amount), IFluidHandler.FluidAction.EXECUTE);
    }

    @Override
    protected Component text() {
        return InfoSource.gas(amount(), capacity());
    }

    private static FluidStack biogas(int amount) {
        return amount <= 0 ? FluidStack.EMPTY : new FluidStack(ModFluids.BIOGAS.get(), amount);
    }

    public IFluidHandler handler(@Nullable Direction side) {
        return new Access(this, side);
    }

    private record Access(GasTankBlockEntity tank, @Nullable Direction side) implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int index) {
            return biogas(tank.amount());
        }

        @Override
        public int getTankCapacity(int index) {
            return tank.capacity();
        }

        @Override
        public boolean isFluidValid(int index, FluidStack stack) {
            return stack.is(ModFluids.BIOGAS.get());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return tank.isRemoved() || !tank.takes(side) || !isFluidValid(0, resource) ? 0
                    : tank.insert(resource.getAmount(), action.simulate());
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return isFluidValid(0, resource) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return tank.isRemoved() || !tank.gives(side) ? FluidStack.EMPTY : biogas(tank.extract(maxDrain, action.simulate()));
        }
    }
}
