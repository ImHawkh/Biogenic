package biogenic.network;

import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModFluids;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** Way into the network. Used for gas pipes and power cables. */
public class PipeBlockEntity extends BlockEntity implements InfoSource {
    public PipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PIPE.get(), pos, state);
    }

    public IFluidHandler gasHandler(@Nullable Direction side) {
        return new GasInput(this, side == null ? null : worldPosition.relative(side));
    }

    public IEnergyStorage energyHandler(@Nullable Direction side) {
        return new EnergyInput(this, side == null ? null : worldPosition.relative(side));
    }

    public Transport transport() {
        return getBlockState().getBlock() instanceof PipeBlock pipe ? pipe.transport() : Transport.GAS;
    }

    public int limit() {
        return getBlockState().getBlock() instanceof PipeBlock pipe ? pipe.transport().limit(pipe.tier()) : 0;
    }

    /** What the whole network moved during the last second. */
    public long movedPerSecond() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        return transport() == Transport.GAS
                ? PipeNetwork.get(serverLevel, worldPosition, Capabilities.FluidHandler.BLOCK).movedPerSecond()
                : PipeNetwork.get(serverLevel, worldPosition, Capabilities.EnergyStorage.BLOCK).movedPerSecond();
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        long moved = movedPerSecond();
        if (moved == 0) {
            lines.accept(InfoSource.info("empty"));
        } else if (transport() == Transport.ENERGY) {
            lines.accept(InfoSource.info("contains_energy"));
        } else if (level instanceof ServerLevel serverLevel) {
            // Both gases can share the same pipes.
            PipeNetwork<IFluidHandler> network = PipeNetwork.get(serverLevel, worldPosition, Capabilities.FluidHandler.BLOCK);
            if (network.sees(false)) {
                lines.accept(InfoSource.info("contains_gas"));
            }
            if (network.sees(true)) {
                lines.accept(InfoSource.info("contains_carbon_dioxide"));
            }
        }
        lines.accept(InfoSource.flow(transport(), moved, limit()));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        invalidateNetwork();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        invalidateNetwork();
    }

    private void invalidateNetwork() {
        if (level instanceof ServerLevel serverLevel) {
            PipeNetwork.invalidate(serverLevel, worldPosition);
        }
    }

    private record GasInput(PipeBlockEntity pipe, @Nullable BlockPos source) implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return 1000;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return ModFluids.isGas(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource) || pipe.isRemoved() || !(pipe.level instanceof ServerLevel serverLevel)) {
                return 0;
            }
            PipeNetwork<IFluidHandler> network = PipeNetwork.get(serverLevel, pipe.worldPosition, Capabilities.FluidHandler.BLOCK);
            int moved = network.distribute(resource.getAmount(), action.simulate(), source, (handler, amount, simulate) ->
                    handler.fill(resource.copyWithAmount(amount), simulate ? FluidAction.SIMULATE : FluidAction.EXECUTE));
            if (moved > 0 && action.execute()) {
                network.sawGas(resource.is(ModFluids.CARBON_DIOXIDE.get()));
            }
            return moved;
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

    private record EnergyInput(PipeBlockEntity pipe, @Nullable BlockPos source) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            if (pipe.isRemoved() || !(pipe.level instanceof ServerLevel serverLevel)) {
                return 0;
            }
            return PipeNetwork.get(serverLevel, pipe.worldPosition, Capabilities.EnergyStorage.BLOCK)
                    .distribute(toReceive, simulate, source, (handler, amount, simulated) ->
                            handler.canReceive() ? handler.receiveEnergy(amount, simulated) : 0);
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return 0;
        }

        @Override
        public int getMaxEnergyStored() {
            return 1000;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
