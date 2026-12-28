package biogenic.machine;

import biogenic.Config;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModSounds;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The dismantler takes things apart into scrap and other parts. The recycler melts scrap into ingots. It also takes
 * whole things, but then some of the metal is lost.
 */
public class MetalBlockEntity extends MachineBlockEntity {
    /** Scrap is small, so it melts faster and needs less energy. */
    private static final int SCRAP_SPEED = 4;

    private final boolean dismantles;
    /** Metal that is not enough for a whole piece yet, see {@link MetalValue#INGOT}. */
    private final long[] rest = new long[Metal.values().length];
    private int slot;

    private MetalBlockEntity(BlockEntityType<?> type, boolean dismantles, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.dismantles = dismantles;
    }

    public static MetalBlockEntity dismantler(BlockPos pos, BlockState state) {
        return new MetalBlockEntity(ModBlockEntities.DISMANTLER.get(), true, pos, state);
    }

    public static MetalBlockEntity recycler(BlockPos pos, BlockState state) {
        return new MetalBlockEntity(ModBlockEntities.METAL_RECYCLER.get(), false, pos, state);
    }

    public static boolean isDismantled(ItemStack stack) {
        return MetalValue.of(stack) != null;
    }

    public static boolean isRecycled(ItemStack stack) {
        return Metal.ofScrap(stack) != null || MetalValue.of(stack) != null;
    }

    @Override
    protected boolean accepts(ItemStack stack) {
        return dismantles ? isDismantled(stack) : isRecycled(stack);
    }

    @Override
    protected boolean prepare() {
        for (slot = 0; slot < INPUTS; slot++) {
            if (accepts(items().getStackInSlot(slot))) {
                return true;
            }
        }
        return false;
    }

    private boolean isScrap() {
        return Metal.ofScrap(items().getStackInSlot(slot)) != null;
    }

    @Override
    protected int ticks() {
        return isScrap() ? Math.ceilDiv(Config.METAL_TICKS.get(), SCRAP_SPEED) : Config.METAL_TICKS.get();
    }

    @Override
    protected int energyNeeded() {
        return isScrap() ? Config.METAL_ENERGY.get() / SCRAP_SPEED : Config.METAL_ENERGY.get();
    }

    @Override
    protected boolean finish(boolean simulate) {
        ItemStack stack = items().getStackInSlot(slot);
        MetalValue value = MetalValue.of(stack);
        Metal metal = Metal.ofScrap(stack);
        long amount = MetalValue.INGOT;
        List<ItemStack> products = new ArrayList<>();
        if (metal == null) {
            metal = value.metal();
            amount = value.amount(stack, dismantles ? 100 : Config.RECYCLER_PERCENT.get());
            if (dismantles) {
                value.parts().forEach(part -> products.add(part.stack()));
            }
        }
        long total = rest[metal.ordinal()] + amount;
        int pieces = (int) (total / MetalValue.INGOT);
        if (pieces > 0) {
            products.add(new ItemStack(dismantles ? metal.scrap() : metal.ingot(), pieces));
        }
        if (!store(products, simulate)) {
            return false;
        }
        if (!simulate) {
            rest[metal.ordinal()] = total % MetalValue.INGOT;
            items().extractItem(slot, 1, false);
        }
        return true;
    }

    @Override
    protected SoundEvent sound() {
        return dismantles ? ModSounds.DISMANTLER.get() : ModSounds.METAL_RECYCLER.get();
    }

    @Override
    protected void dropContents() {
        super.dropContents();
        for (Metal metal : Metal.values()) {
            int nuggets = (int) (rest[metal.ordinal()] / MetalValue.NUGGET);
            if (metal.nugget() != null && nuggets > 0) {
                drop(new ItemStack(metal.nugget(), nuggets));
            }
        }
        Arrays.fill(rest, 0);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLongArray("Rest", rest);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        long[] saved = tag.getLongArray("Rest");
        for (int i = 0; i < rest.length; i++) {
            rest[i] = i < saved.length ? Math.clamp(saved[i], 0, MetalValue.INGOT - 1) : 0;
        }
    }
}
