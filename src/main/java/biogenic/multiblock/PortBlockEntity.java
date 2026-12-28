package biogenic.multiblock;

import biogenic.FlowMeter;
import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.registry.ModBlockEntities;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.EmptyFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.EmptyItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Forwards everything to its controller. The handlers stay the same object for the whole life of the port and look the
 * controller up on every call, so pipes never keep a stale connection when a plant is taken apart.
 */
public class PortBlockEntity extends BlockEntity implements InfoSource {
    private static final IEnergyStorage NO_ENERGY = new EnergyStorage(0);

    private final IItemHandler itemHandler = new ItemView(() -> {
        ControllerBlockEntity controller = controller();
        return controller == null ? EmptyItemHandler.INSTANCE
                : controller.portItems(getBlockState().getValue(ItemPortBlock.OUTPUT));
    });
    private final IFluidHandler gasHandler = new GasView(() -> {
        ControllerBlockEntity controller = controller();
        return controller == null ? EmptyFluidHandler.INSTANCE : controller.portGas();
    });
    private final IEnergyStorage energyHandler = new EnergyView(() -> {
        ControllerBlockEntity controller = controller();
        return controller == null ? NO_ENERGY : controller.portEnergy();
    });
    private final FlowMeter meter = new FlowMeter();
    @Nullable
    private ControllerBlockEntity controller;

    public PortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PORT.get(), pos, state);
    }

    @Nullable
    public ControllerBlockEntity controller() {
        return controller != null && !controller.isRemoved() && controller.isRunnable() ? controller : null;
    }

    void setController(@Nullable ControllerBlockEntity controller) {
        this.controller = controller;
    }

    public IItemHandler itemHandler() {
        return itemHandler;
    }

    public IFluidHandler gasHandler() {
        return gasHandler;
    }

    public IEnergyStorage energyHandler() {
        return energyHandler;
    }

    public Transport transport() {
        return getBlockState().getBlock() instanceof PortBlock port ? port.transport() : Transport.ITEMS;
    }

    public int limit() {
        return getBlockState().getBlock() instanceof PortBlock port ? port.transport().limit(port.tier()) : 0;
    }

    /** How much may still pass right now. */
    int left() {
        return meter.left(level.getGameTime(), limit(), transport().period());
    }

    void use(int amount) {
        if (amount > 0) {
            meter.use(level.getGameTime(), amount);
        }
    }

    public long movedPerSecond() {
        return meter.perSecond(level.getGameTime());
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        if (transport() == Transport.ITEMS) {
            lines.accept(InfoSource.info(getBlockState().getValue(ItemPortBlock.OUTPUT) ? "output" : "input"));
        }
        lines.accept(InfoSource.flow(transport(), movedPerSecond(), limit()));
        ControllerBlockEntity plant = controller();
        if (plant == null) {
            lines.accept(InfoSource.info("no_plant").copy().withStyle(ChatFormatting.RED));
        } else {
            plant.addPortInfo(this, lines);
        }
    }

    private class ItemView implements IItemHandler {
        private final Supplier<IItemHandler> target;

        ItemView(Supplier<IItemHandler> target) {
            this.target = target;
        }

        @Override
        public int getSlots() {
            return target.get().getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return valid(slot) ? target.get().getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            int amount = valid(slot) ? Math.min(stack.getCount(), left()) : 0;
            if (amount == 0) {
                return stack;
            }
            int moved = amount - target.get().insertItem(slot, stack.copyWithCount(amount), simulate).getCount();
            if (!simulate) {
                use(moved);
            }
            return moved == 0 ? stack : stack.copyWithCount(stack.getCount() - moved);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            int allowed = valid(slot) ? Math.min(amount, left()) : 0;
            if (allowed <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = target.get().extractItem(slot, allowed, simulate);
            if (!simulate) {
                use(stack.getCount());
            }
            return stack;
        }

        @Override
        public int getSlotLimit(int slot) {
            return valid(slot) ? target.get().getSlotLimit(slot) : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return valid(slot) && target.get().isItemValid(slot, stack);
        }

        // The slot count can shrink between two calls of another mod.
        private boolean valid(int slot) {
            return slot >= 0 && slot < getSlots();
        }
    }

    private class GasView implements IFluidHandler {
        private final Supplier<IFluidHandler> target;

        GasView(Supplier<IFluidHandler> target) {
            this.target = target;
        }

        @Override
        public int getTanks() {
            return target.get().getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return target.get().getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return target.get().getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return target.get().isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            int amount = Math.min(resource.getAmount(), left());
            int moved = amount <= 0 ? 0 : target.get().fill(resource.copyWithAmount(amount), action);
            if (action.execute()) {
                use(moved);
            }
            return moved;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            int amount = Math.min(resource.getAmount(), left());
            return amount <= 0 ? FluidStack.EMPTY : count(target.get().drain(resource.copyWithAmount(amount), action), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            int amount = Math.min(maxDrain, left());
            return amount <= 0 ? FluidStack.EMPTY : count(target.get().drain(amount, action), action);
        }

        private FluidStack count(FluidStack moved, FluidAction action) {
            if (action.execute()) {
                use(moved.getAmount());
            }
            return moved;
        }
    }

    private class EnergyView implements IEnergyStorage {
        private final Supplier<IEnergyStorage> target;

        EnergyView(Supplier<IEnergyStorage> target) {
            this.target = target;
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int amount = Math.min(toReceive, left());
            int moved = amount <= 0 ? 0 : target.get().receiveEnergy(amount, simulate);
            if (!simulate) {
                use(moved);
            }
            return moved;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            int amount = Math.min(toExtract, left());
            int moved = amount <= 0 ? 0 : target.get().extractEnergy(amount, simulate);
            if (!simulate) {
                use(moved);
            }
            return moved;
        }

        @Override
        public int getEnergyStored() {
            return target.get().getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return target.get().getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return target.get().canExtract();
        }

        @Override
        public boolean canReceive() {
            return target.get().canReceive();
        }
    }
}
