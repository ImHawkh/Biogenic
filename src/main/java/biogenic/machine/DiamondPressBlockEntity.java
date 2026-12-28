package biogenic.machine;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.registry.ModSounds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

/** Presses coal and carbon dioxide into rough diamonds. */
public class DiamondPressBlockEntity extends GasMachineBlockEntity {
    public DiamondPressBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DIAMOND_PRESS.get(), pos, state, "CarbonDioxide");
    }

    /** No charcoal, it would turn trees into diamonds. */
    public static boolean isPressed(ItemStack stack) {
        return stack.is(Items.COAL);
    }

    /** Enough for the diamond in work and the next one. */
    public static int gasCapacity() {
        return Config.PRESS_CARBON_DIOXIDE.get() * 2;
    }

    @Override
    protected boolean accepts(ItemStack stack) {
        return isPressed(stack);
    }

    @Override
    protected boolean prepare() {
        return inputCount() >= Config.PRESS_COAL.get();
    }

    @Override
    protected Status idle() {
        return inputCount() > 0 ? Status.NEEDS_COAL : Status.IDLE;
    }

    @Override
    protected boolean finishItems(boolean simulate) {
        if (!store(List.of(new ItemStack(ModItems.ROUGH_DIAMOND.get())), simulate)) {
            return false;
        }
        if (!simulate) {
            useInput(Config.PRESS_COAL.get());
        }
        return true;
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
    protected int gasNeeded() {
        return Math.max(1, Config.PRESS_CARBON_DIOXIDE.get() - getBlockState().getValue(MachineBlock.TIER).ordinal() * Config.PRESS_SAVED.get());
    }

    @Override
    public Fluid fluid() {
        return ModFluids.CARBON_DIOXIDE.get();
    }

    @Override
    protected int capacity() {
        return gasCapacity();
    }

    @Override
    protected Component gasText(long amount, long capacity) {
        return InfoSource.carbonDioxide(amount, capacity);
    }

    @Override
    protected SoundEvent sound() {
        return ModSounds.DIAMOND_PRESS.get();
    }

    @Override
    protected String inputName() {
        return "coal";
    }
}
