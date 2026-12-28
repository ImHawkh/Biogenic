package biogenic.shredder;

import biogenic.Config;
import biogenic.GasValue;
import biogenic.InfoSource;
import biogenic.client.MachineSounds;
import biogenic.menu.ShredderMenu;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModItems;
import biogenic.registry.ModSounds;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Turns trash into shredded waste that is worth more biogas. Needs energy. */
public class ShredderBlockEntity extends BlockEntity implements MenuProvider, InfoSource {
    public static final int INPUTS = 9;
    public static final int SLOTS = INPUTS + 3;
    private static final int MIN_ENERGY_CAPACITY = 400_000;
    private static final int PUSH_INTERVAL = 5;
    private static final int LIT_COOLDOWN = 10;

    public enum Status {
        IDLE, WORKING, NO_ENERGY, OUTPUT_FULL, STOPPED;

        public Component text() {
            return Component.translatable("gui.biogenic.shredder." + name().toLowerCase(Locale.ROOT));
        }
    }

    private final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot < INPUTS && isShreddable(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final IItemHandler access = new Access();
    private final IEnergyStorage energyInput = new EnergyInput();
    private int energy;
    /** Gas value of trash that was already taken but not yet turned into waste, in percent of a mB. */
    private long shredded;
    private int progress;
    private int litTicks;
    private Status status = Status.IDLE;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            // Menu data is sent as 16 bit numbers, so bigger values are split.
            return switch (index) {
                case 0 -> energy & 0xFFFF;
                case 1 -> energy >>> 16;
                case 2 -> progress * 100 / Config.SHREDDER_TICKS.get();
                case 3 -> status.ordinal();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return ShredderMenu.DATA_COUNT;
        }
    };

    public ShredderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHREDDER.get(), pos, state);
    }

    /** Shredding twice would create gas out of nothing. */
    public static boolean isShreddable(ItemStack stack) {
        return GasValue.of(stack) > 0 && !stack.is(ModItems.SHREDDED_WASTE.get());
    }

    public static int energyCapacity() {
        return Math.max(MIN_ENERGY_CAPACITY, Config.SHREDDER_ENERGY.get());
    }

    /** Value in percent of a mB, so nothing is lost by rounding. */
    public static long shreddedValue(ItemStack stack) {
        return (long) GasValue.of(stack) * Config.SHREDDER_GAS_PERCENT.get();
    }

    /** What one shredded waste is worth, in the same unit. */
    public static long wasteValue() {
        return GasValue.of(new ItemStack(ModItems.SHREDDED_WASTE.get())) * 100L;
    }

    public IItemHandler access() {
        return access;
    }

    public ItemStackHandler items() {
        return items;
    }

    public IEnergyStorage energy() {
        return energyInput;
    }

    public Status status() {
        return status;
    }

    void serverTick() {
        if (level.getGameTime() % PUSH_INTERVAL == 0) {
            pushOutput();
        }
        status = work();
        if (status == Status.WORKING) {
            litTicks = LIT_COOLDOWN;
        } else if (litTicks > 0) {
            litTicks--;
        }
        boolean lit = litTicks > 0;
        if (getBlockState().getValue(ShredderBlock.LIT) != lit) {
            level.setBlock(worldPosition, getBlockState().setValue(ShredderBlock.LIT, lit), Block.UPDATE_CLIENTS);
        }
    }

    void clientTick() {
        if (getBlockState().getValue(ShredderBlock.LIT)) {
            MachineSounds.loop(this, ModSounds.SHREDDER.get(), 0.4F + 0.1F * speed());
        }
    }

    private int speed() {
        return getBlockState().getValue(ShredderBlock.TIER).speed();
    }

    private Status work() {
        if (level.hasNeighborSignal(worldPosition)) {
            return Status.STOPPED;
        }
        long needed = wasteValue();
        if (needed == 0) {
            return Status.IDLE;
        }
        for (int slot = 0; slot < INPUTS && shredded < needed; slot++) {
            take(slot, needed);
        }
        if (shredded < needed) {
            return Status.IDLE;
        }
        if (freeOutput() < 0) {
            return Status.OUTPUT_FULL;
        }
        int ticks = Config.SHREDDER_TICKS.get();
        int step = Math.min(speed(), ticks);
        int cost = Math.ceilDiv(Config.SHREDDER_ENERGY.get(), ticks) * step;
        if (energy < cost) {
            return Status.NO_ENERGY;
        }
        energy -= cost;
        progress += step;
        if (progress >= ticks) {
            // The rest counts for the next one, otherwise three times the speed would come out slower.
            progress = Math.min(progress - ticks, ticks - 1);
            shredded -= needed;
            int slot = freeOutput();
            items.setStackInSlot(slot, new ItemStack(ModItems.SHREDDED_WASTE.get(), items.getStackInSlot(slot).getCount() + 1));
        }
        level.blockEntityChanged(worldPosition);
        return Status.WORKING;
    }

    private void take(int slot, long needed) {
        long value = shreddedValue(items.getStackInSlot(slot));
        if (value > 0) {
            ItemStack used = items.extractItem(slot, (int) Math.min(Math.ceilDiv(needed - shredded, value), Integer.MAX_VALUE), false);
            shredded += value * used.getCount();
            if (used.hasCraftingRemainingItem()) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(),
                        used.getCraftingRemainingItem().copyWithCount(used.getCount()));
            }
        }
    }

    private int freeOutput() {
        for (int slot = INPUTS; slot < SLOTS; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.getCount() < ModItems.SHREDDED_WASTE.get().getDefaultMaxStackSize()) {
                return slot;
            }
        }
        return -1;
    }

    private void pushOutput() {
        Direction front = getBlockState().getValue(ShredderBlock.FACING);
        BlockPos target = worldPosition.relative(front);
        if (!level.isLoaded(target)) {
            return;
        }
        IItemHandler handler = null;
        for (int slot = INPUTS; slot < SLOTS; slot++) {
            ItemStack stack = items.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (handler == null) {
                handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, front.getOpposite());
                if (handler == null) {
                    return;
                }
            }
            ItemStack rest = ItemHandlerHelper.insertItemStacked(handler, stack.copy(), false);
            if (rest.getCount() != stack.getCount()) {
                items.setStackInSlot(slot, rest);
            }
        }
    }

    void dropContents() {
        for (int slot = 0; slot < SLOTS; slot++) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), items.getStackInSlot(slot));
            items.setStackInSlot(slot, ItemStack.EMPTY);
        }
        // Big items like hay bales are worth more than one waste.
        long needed = wasteValue();
        if (needed > 0 && shredded >= needed) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    new ItemStack(ModItems.SHREDDED_WASTE.get(), (int) Math.min(shredded / needed, 64)));
        }
        shredded = 0;
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        lines.accept(status == Status.STOPPED ? status.text().copy().withStyle(ChatFormatting.RED) : status.text());
        int trash = 0;
        for (int slot = 0; slot < INPUTS; slot++) {
            trash += items.getStackInSlot(slot).getCount();
        }
        lines.accept(InfoSource.info("trash", InfoSource.number(trash), InfoSource.number(INPUTS * 64L)));
        lines.accept(InfoSource.energy(energy, energyCapacity()));
        if (speed() > 1) {
            lines.accept(InfoSource.info("speed", speed()));
        }
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ShredderMenu(id, inventory, data, items, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", items.serializeNBT(registries));
        tag.putInt("Energy", energy);
        tag.putLong("Shredded", shredded);
        tag.putInt("Progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.deserializeNBT(registries, tag.getCompound("Items"));
        energy = Math.max(tag.getInt("Energy"), 0);
        shredded = Math.max(tag.getLong("Shredded"), 0);
        progress = tag.getInt("Progress");
    }

    /** From outside, trash only goes in and waste only comes out. */
    private class Access implements IItemHandler {
        @Override
        public int getSlots() {
            return SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isRemoved() ? stack : items.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot < INPUTS || isRemoved() ? ItemStack.EMPTY : items.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return items.isItemValid(slot, stack);
        }
    }

    private class EnergyInput implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int received = Math.clamp(energyCapacity() - energy, 0, Math.max(toReceive, 0));
            if (!simulate && received > 0) {
                energy += received;
                level.blockEntityChanged(worldPosition);
            }
            return received;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return energyCapacity();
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
