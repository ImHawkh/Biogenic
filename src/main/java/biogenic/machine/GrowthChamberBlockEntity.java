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

/** Grows a rough diamond in biogas until there is enough for more than one diamond. */
public class GrowthChamberBlockEntity extends GasMachineBlockEntity {
    public GrowthChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GROWTH_CHAMBER.get(), pos, state, "Biogas");
    }

    /** No finished diamonds, they could be doubled forever. */
    public static boolean isGrown(ItemStack stack) {
        return stack.is(ModItems.ROUGH_DIAMOND.get());
    }

    /** Enough for the diamond in work and the next one. */
    public static int gasCapacity() {
        return Config.CHAMBER_GAS.get() * 2;
    }

    @Override
    protected boolean accepts(ItemStack stack) {
        return isGrown(stack);
    }

    @Override
    protected boolean prepare() {
        return inputCount() > 0;
    }

    @Override
    protected boolean finishItems(boolean simulate) {
        if (!store(List.of(new ItemStack(Items.DIAMOND, Config.CHAMBER_DIAMONDS.get())), simulate)) {
            return false;
        }
        if (!simulate) {
            useInput(1);
        }
        return true;
    }

    @Override
    protected int ticks() {
        return Config.CHAMBER_TICKS.get();
    }

    @Override
    protected int energyNeeded() {
        return Config.CHAMBER_ENERGY.get();
    }

    @Override
    protected int gasNeeded() {
        return Config.CHAMBER_GAS.get();
    }

    @Override
    public Fluid fluid() {
        return ModFluids.BIOGAS.get();
    }

    @Override
    protected int capacity() {
        return gasCapacity();
    }

    @Override
    protected Component gasText(long amount, long capacity) {
        return InfoSource.gas(amount, capacity);
    }

    @Override
    protected SoundEvent sound() {
        return ModSounds.GROWTH_CHAMBER.get();
    }

    @Override
    protected String inputName() {
        return "rough_diamonds";
    }
}
