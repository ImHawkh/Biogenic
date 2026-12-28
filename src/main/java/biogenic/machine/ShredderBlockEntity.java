package biogenic.machine;

import biogenic.Config;
import biogenic.GasValue;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModItems;
import biogenic.registry.ModSounds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Turns trash into shredded waste that is worth more biogas. */
public class ShredderBlockEntity extends MachineBlockEntity {
    /** Gas value of trash that was already taken but not yet turned into waste, in percent of a mB. */
    private long shredded;

    public ShredderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHREDDER.get(), pos, state);
    }

    /** Shredding twice would create gas out of nothing. */
    public static boolean isShreddable(ItemStack stack) {
        return GasValue.of(stack) > 0 && !stack.is(ModItems.SHREDDED_WASTE.get());
    }

    /** Value in percent of a mB, so nothing is lost by rounding. */
    public static long shreddedValue(ItemStack stack) {
        return (long) GasValue.of(stack) * Config.SHREDDER_GAS_PERCENT.get();
    }

    /** What one shredded waste is worth, in the same unit. */
    public static long wasteValue() {
        return GasValue.of(new ItemStack(ModItems.SHREDDED_WASTE.get())) * 100L;
    }

    @Override
    protected boolean accepts(ItemStack stack) {
        return isShreddable(stack);
    }

    @Override
    protected boolean prepare() {
        long needed = wasteValue();
        for (int slot = 0; slot < INPUTS && shredded < needed; slot++) {
            take(slot, needed);
        }
        return needed > 0 && shredded >= needed;
    }

    private void take(int slot, long needed) {
        long value = shreddedValue(items().getStackInSlot(slot));
        if (value > 0) {
            ItemStack used = items().extractItem(slot, (int) Math.min(Math.ceilDiv(needed - shredded, value), Integer.MAX_VALUE), false);
            shredded += value * used.getCount();
            if (used.hasCraftingRemainingItem()) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(),
                        used.getCraftingRemainingItem().copyWithCount(used.getCount()));
            }
        }
    }

    @Override
    protected int ticks() {
        return Config.SHREDDER_TICKS.get();
    }

    @Override
    protected int energyNeeded() {
        return Config.SHREDDER_ENERGY.get();
    }

    @Override
    protected boolean finish(boolean simulate) {
        if (!store(List.of(new ItemStack(ModItems.SHREDDED_WASTE.get())), simulate)) {
            return false;
        }
        if (!simulate) {
            shredded -= wasteValue();
        }
        return true;
    }

    @Override
    protected SoundEvent sound() {
        return ModSounds.SHREDDER.get();
    }

    @Override
    protected void dropContents() {
        super.dropContents();
        // Big items like hay bales are worth more than one waste.
        long needed = wasteValue();
        if (needed > 0 && shredded >= needed) {
            drop(new ItemStack(ModItems.SHREDDED_WASTE.get(), (int) Math.min(shredded / needed, 64)));
        }
        shredded = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("Shredded", shredded);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        shredded = Math.max(tag.getLong("Shredded"), 0);
    }
}
