package biogenic.storage;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModComponents;
import biogenic.registry.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** Holds one kind of gas at a time. An empty tank takes whatever comes first. */
public class GasTankBlockEntity extends StorageBlockEntity {
    private static final String KIND = "CarbonDioxide";

    private boolean carbonDioxide;

    public GasTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GAS_TANK.get(), pos, state);
    }

    @Override
    public int capacity() {
        return Config.TANK_CAPACITY.get();
    }

    @Override
    protected DataComponentType<Integer> component() {
        return carbonDioxide ? ModComponents.CARBON_DIOXIDE.get() : ModComponents.GAS.get();
    }

    @Override
    protected int push(int amount, BlockPos target, Direction side) {
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, target, side);
        return handler == null ? 0 : handler.fill(gas(amount), IFluidHandler.FluidAction.EXECUTE);
    }

    @Override
    protected Component text() {
        return carbonDioxide && amount() > 0 ? InfoSource.carbonDioxide(amount(), capacity()) : InfoSource.gas(amount(), capacity());
    }

    private Fluid fluid() {
        return carbonDioxide ? ModFluids.CARBON_DIOXIDE.get() : ModFluids.BIOGAS.get();
    }

    private FluidStack gas(int amount) {
        return amount <= 0 ? FluidStack.EMPTY : new FluidStack(fluid(), amount);
    }

    private int fill(FluidStack resource, boolean simulate) {
        if (amount() > 0 && !resource.is(fluid())) {
            return 0;
        }
        if (!simulate && !resource.isEmpty()) {
            carbonDioxide = resource.is(ModFluids.CARBON_DIOXIDE.get());
        }
        return insert(resource.getAmount(), simulate);
    }

    @Override
    protected BlockState shown(BlockState state) {
        return super.shown(state).setValue(GasTankBlock.CARBON_DIOXIDE, carbonDioxide && amount() > 0);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean(KIND, carbonDioxide);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        carbonDioxide = tag.getBoolean(KIND);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput components) {
        // Decides which component holds the amount.
        carbonDioxide = components.getOrDefault(ModComponents.CARBON_DIOXIDE, 0) > 0;
        super.applyImplicitComponents(components);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(KIND);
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
            return tank.gas(tank.amount());
        }

        @Override
        public int getTankCapacity(int index) {
            return tank.capacity();
        }

        @Override
        public boolean isFluidValid(int index, FluidStack stack) {
            return ModFluids.isGas(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return tank.isRemoved() || !tank.takes(side) || !isFluidValid(0, resource) ? 0
                    : tank.fill(resource, action.simulate());
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return resource.is(tank.fluid()) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return tank.isRemoved() || !tank.gives(side) ? FluidStack.EMPTY : tank.gas(tank.extract(maxDrain, action.simulate()));
        }
    }
}
