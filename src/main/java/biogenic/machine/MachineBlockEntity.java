package biogenic.machine;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.client.MachineSounds;
import biogenic.conveyor.BeltBlock;
import biogenic.menu.MachineMenu;
import biogenic.multiblock.ItemPortBlock;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** A single block that uses energy to turn items into others. */
public abstract class MachineBlockEntity extends BlockEntity implements MenuProvider, InfoSource {
    public static final int INPUTS = 9;
    public static final int SLOTS = INPUTS + 3;
    private static final int MIN_ENERGY_CAPACITY = 400_000;
    private static final int PUSH_INTERVAL = 5;
    private static final int LIT_COOLDOWN = 10;

    public enum Status {
        IDLE, WORKING, NO_ENERGY, OUTPUT_FULL, STOPPED, NO_GAS, NEEDS_COAL;

        public Component text() {
            return Component.translatable("gui.biogenic.machine." + name().toLowerCase(Locale.ROOT));
        }
    }

    private final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot < INPUTS && accepts(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final IItemHandler access = new Access();
    private final IEnergyStorage energyInput = new EnergyInput();
    private int energy;
    private int progress;
    /** 0 to 100 */
    private int shownProgress;
    private int litTicks;
    private Status status = Status.IDLE;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            // Menu data is sent as 16 bit numbers, so bigger values are split.
            return switch (index) {
                case 0 -> energy & 0xFFFF;
                case 1 -> energy >>> 16;
                case 2 -> shownProgress;
                case 3 -> status.ordinal();
                case 4 -> gas() & 0xFFFF;
                case 5 -> gas() >>> 16;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return MachineMenu.DATA_COUNT;
        }
    };

    protected MachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected abstract boolean accepts(ItemStack stack);

    /** Picks the next work. Returns false if there is nothing to do. */
    protected abstract boolean prepare();

    /** Ticks for the prepared work, without upgrades. */
    protected abstract int ticks();

    /** FE for the prepared work. */
    protected abstract int energyNeeded();

    /** Swaps the prepared work for its products. Returns false and changes nothing if there is no room. */
    protected abstract boolean finish(boolean simulate);

    protected abstract SoundEvent sound();

    /** Shown while there is nothing to do. */
    protected Status idle() {
        return Status.IDLE;
    }

    /** Gas in mB, for machines that need some. */
    protected int gas() {
        return 0;
    }

    /** Gas in mB for the prepared work. */
    protected int gasNeeded() {
        return 0;
    }

    /** Names what goes in, see the info texts. */
    protected String inputName() {
        return "trash";
    }

    public static int energyCapacity() {
        // Press and chamber only need enough for one tick at their highest speed.
        long slow = 3L * Math.max(Math.ceilDiv(Config.PRESS_ENERGY.get(), Config.PRESS_TICKS.get()),
                Math.ceilDiv(Config.CHAMBER_ENERGY.get(), Config.CHAMBER_TICKS.get()));
        return (int) Math.min(Integer.MAX_VALUE, Math.max(Math.max(MIN_ENERGY_CAPACITY, slow),
                Math.max(Config.SHREDDER_ENERGY.get(), Config.METAL_ENERGY.get())));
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
            turnToBelt();
            pushOutput();
        }
        status = work();
        if (status == Status.WORKING) {
            litTicks = LIT_COOLDOWN;
        } else if (litTicks > 0) {
            litTicks--;
        }
        boolean lit = litTicks > 0;
        if (getBlockState().getValue(MachineBlock.LIT) != lit) {
            level.setBlock(worldPosition, getBlockState().setValue(MachineBlock.LIT, lit), Block.UPDATE_CLIENTS);
        }
    }

    void clientTick() {
        if (getBlockState().getValue(MachineBlock.LIT)) {
            MachineSounds.loop(this, sound(), 0.4F + 0.1F * speed());
        }
    }

    private int speed() {
        return getBlockState().getValue(MachineBlock.TIER).speed();
    }

    private Status work() {
        if (level.hasNeighborSignal(worldPosition)) {
            return Status.STOPPED;
        }
        if (!prepare()) {
            shownProgress = 0;
            return idle();
        }
        if (!finish(true)) {
            return Status.OUTPUT_FULL;
        }
        if (gas() < gasNeeded()) {
            return Status.NO_GAS;
        }
        int ticks = ticks();
        int step = Math.min(speed(), ticks);
        int cost = Math.ceilDiv(energyNeeded(), ticks) * step;
        if (energy < cost) {
            return Status.NO_ENERGY;
        }
        energy -= cost;
        progress += step;
        if (progress >= ticks) {
            // The rest counts for the next one, otherwise three times the speed would come out slower.
            progress = Math.min(progress - ticks, ticks - 1);
            finish(false);
        }
        shownProgress = Math.min(progress * 100 / ticks, 100);
        level.blockEntityChanged(worldPosition);
        return Status.WORKING;
    }

    /** Puts all products into the output slots or none of them. */
    protected boolean store(List<ItemStack> products, boolean simulate) {
        ItemStack[] slots = new ItemStack[SLOTS - INPUTS];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = items.getStackInSlot(INPUTS + i).copy();
        }
        for (ItemStack product : products) {
            int left = product.getCount();
            // Fill up started stacks first.
            for (int i = 0; i < slots.length * 2 && left > 0; i++) {
                ItemStack stack = slots[i % slots.length];
                if (i < slots.length ? ItemStack.isSameItemSameComponents(stack, product) : stack.isEmpty()) {
                    int moved = Math.min(left, product.getMaxStackSize() - stack.getCount());
                    slots[i % slots.length] = product.copyWithCount(stack.getCount() + moved);
                    left -= moved;
                }
            }
            if (left > 0) {
                return false;
            }
        }
        if (!simulate) {
            for (int i = 0; i < slots.length; i++) {
                items.setStackInSlot(INPUTS + i, slots[i]);
            }
        }
        return true;
    }

    /** Whether products can go out on this side. Whatever points at the machine only brings something. */
    private static boolean takesProducts(Level level, BlockPos pos, Direction side) {
        BlockPos target = pos.relative(side);
        if (!level.isLoaded(target)) {
            return false;
        }
        BlockState state = level.getBlockState(target);
        if (state.getBlock() instanceof MachineBlock && state.getValue(MachineBlock.FACING) == side.getOpposite()
                || state.getBlock() instanceof HopperBlock && state.getValue(HopperBlock.FACING) == side.getOpposite()
                || state.getBlock() instanceof ItemPortBlock && state.getValue(ItemPortBlock.OUTPUT)) {
            return false;
        }
        return level.getCapability(Capabilities.ItemHandler.BLOCK, target, side.getOpposite()) != null;
    }

    /** The next side for the wrench. Skips sides without a use as long as there is a better one. */
    public static Direction nextFront(Level level, BlockPos pos, Direction front) {
        for (Direction side = front.getClockWise(); side != front; side = side.getClockWise()) {
            if (takesProducts(level, pos, side)) {
                return side;
            }
        }
        return front.getClockWise();
    }

    /** Turns to a belt that takes the products, unless the front is already in use. Belts that lead away go first. */
    private void turnToBelt() {
        Direction front = getBlockState().getValue(MachineBlock.FACING);
        if (!level.isLoaded(worldPosition.relative(front)) || takesProducts(level, worldPosition, front)) {
            return;
        }
        Direction found = null;
        for (Direction side = front.getClockWise(); side != front; side = side.getClockWise()) {
            BlockPos target = worldPosition.relative(side);
            if (!level.isLoaded(target)) {
                continue;
            }
            BlockState state = level.getBlockState(target);
            if (!(state.getBlock() instanceof BeltBlock) || !takesProducts(level, worldPosition, side)) {
                continue;
            }
            if (state.getValue(BeltBlock.FACING) == side) {
                found = side;
                break;
            }
            if (found == null) {
                found = side;
            }
        }
        if (found != null) {
            level.setBlock(worldPosition, getBlockState().setValue(MachineBlock.FACING, found), Block.UPDATE_ALL);
        }
    }

    private void pushOutput() {
        Direction front = getBlockState().getValue(MachineBlock.FACING);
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

    protected void dropContents() {
        for (int slot = 0; slot < SLOTS; slot++) {
            drop(items.getStackInSlot(slot));
            items.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    protected void drop(ItemStack stack) {
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        lines.accept(status == Status.STOPPED ? status.text().copy().withStyle(ChatFormatting.RED) : status.text());
        int trash = 0;
        for (int slot = 0; slot < INPUTS; slot++) {
            trash += items.getStackInSlot(slot).getCount();
        }
        lines.accept(InfoSource.info(inputName(), InfoSource.number(trash), InfoSource.number(INPUTS * 64L)));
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
        return new MachineMenu(MachineMenu.typeOf(getType()), id, inventory, data, items, this::accepts, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", items.serializeNBT(registries));
        tag.putInt("Energy", energy);
        tag.putInt("Progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.deserializeNBT(registries, tag.getCompound("Items"));
        energy = Math.max(tag.getInt("Energy"), 0);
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
