package biogenic.machine;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModFluids;
import biogenic.registry.ModSounds;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Presses coal and carbon dioxide into diamonds. */
public class DiamondPressBlockEntity extends MachineBlockEntity {
    private final IFluidHandler gasInput = new GasInput();
    private int gas;

    public DiamondPressBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DIAMOND_PRESS.get(), pos, state);
    }

    /** No charcoal, it would turn trees into diamonds. */
    public static boolean isPressed(ItemStack stack) {
        return stack.is(Items.COAL);
    }

    /** Enough for the diamond in work and the next one. */
    public static int gasCapacity() {
        return Config.PRESS_CARBON_DIOXIDE.get() * 2;
    }

    public IFluidHandler gasInput() {
        return gasInput;
    }

    private int coal() {
        int coal = 0;
        for (int slot = 0; slot < INPUTS; slot++) {
            coal += items().getStackInSlot(slot).getCount();
        }
        return coal;
    }

    @Override
    protected boolean accepts(ItemStack stack) {
        return isPressed(stack);
    }

    @Override
    protected boolean prepare() {
        return coal() >= Config.PRESS_COAL.get();
    }

    @Override
    protected Status idle() {
        return coal() > 0 ? Status.NEEDS_COAL : Status.IDLE;
    }

    @Override
    protected int ticks() {
        return Config.PRESS_TICKS.get();
    }

    @Override
    protected int energyNeeded() {
        return Config.PRESS_ENERGY.get();
    }

    @Override
    protected int gas() {
        return gas;
    }

    @Override
    protected int gasNeeded() {
        return Config.PRESS_CARBON_DIOXIDE.get();
    }

    @Override
    protected boolean finish(boolean simulate) {
        if (!store(List.of(new ItemStack(Items.DIAMOND)), simulate)) {
            return false;
        }
        if (!simulate) {
            gas -= gasNeeded();
            int left = Config.PRESS_COAL.get();
            for (int slot = 0; slot < INPUTS && left > 0; slot++) {
                left -= items().extractItem(slot, left, false).getCount();
            }
        }
        return true;
    }

    @Override
    protected SoundEvent sound() {
        return ModSounds.DIAMOND_PRESS.get();
    }

    @Override
    protected String inputName() {
        return "coal";
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        super.addInfo(lines);
        lines.accept(InfoSource.carbonDioxide(gas, gasCapacity()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("CarbonDioxide", gas);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        gas = Math.max(tag.getInt("CarbonDioxide"), 0);
    }

    /** Takes carbon dioxide on all sides and gives none back. */
    private class GasInput implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return gas == 0 ? FluidStack.EMPTY : new FluidStack(ModFluids.CARBON_DIOXIDE.get(), gas);
        }

        @Override
        public int getTankCapacity(int tank) {
            return gasCapacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.is(ModFluids.CARBON_DIOXIDE.get());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (isRemoved() || !isFluidValid(0, resource)) {
                return 0;
            }
            int filled = Math.clamp(gasCapacity() - gas, 0, resource.getAmount());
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
