package biogenic.multiblock;

import biogenic.Config;
import biogenic.GasValue;
import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.menu.DigesterMenu;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.registry.ModTriggers;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Hollow box, 3x3x3 to 7x7x10 blocks. Turns organic trash into biogas and compost. */
public class DigesterBlockEntity extends HollowPlantBlockEntity {
    public static final int COMPOST_SLOTS = 3;
    private static final BoxFinder FINDER = finder(Transport.ITEMS, Transport.GAS);

    public enum Status {
        IDLE, WORKING, GAS_FULL, COMPOST_FULL, NEEDS_MORE
    }

    private final ItemStackHandler compost = new ItemStackHandler(COMPOST_SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final FluidTank gas = new FluidTank(gasCapacity(1), stack -> stack.is(ModFluids.BIOGAS.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final IFluidHandler gasOutput = new OutputOnly(gas);

    /** Batches being digested at the same time, 0 while waiting. */
    private int batches;
    /** Biogas of all current batches together. */
    private int batchGas;
    private int batchTicks;
    private boolean destroyGas;
    private boolean destroyCompost;
    private Status status = Status.IDLE;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                // Menu data is sent as 16 bit numbers, so bigger values are split.
                case 0 -> gas.getFluidAmount() & 0xFFFF;
                case 1 -> volume;
                case 2 -> status.ordinal();
                case 3 -> progress();
                case 4 -> gasPerSecond() & 0xFFFF;
                case 5 -> gas.getFluidAmount() >>> 16;
                case 7 -> gasPerSecond() >>> 16;
                case 6 -> (destroyGas ? 1 : 0) | (destroyCompost ? 2 : 0);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return DigesterMenu.DATA_COUNT;
        }
    };

    public DigesterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DIGESTER.get(), pos, state, FINDER, Transport.GAS);
    }

    @Override
    protected int value(ItemStack stack) {
        return GasValue.of(stack);
    }

    @Override
    protected IItemHandler products() {
        return compost;
    }

    public ItemStackHandler compost() {
        return compost;
    }

    public FluidTank gas() {
        return gas;
    }

    public Status status() {
        return status;
    }

    public static int gasCapacity(int volume) {
        return 60_000 + 20_000 * Math.max(volume, 1);
    }

    public void toggleDestroyGas() {
        destroyGas = !destroyGas;
        setChanged();
    }

    public void toggleDestroyCompost() {
        destroyCompost = !destroyCompost;
        setChanged();
    }

    /** 0 to 100 */
    public int progress() {
        return batches == 0 ? 0 : Math.min(100, batchTicks * 100 / Config.BATCH_TICKS.get());
    }

    public int gasPerSecond() {
        return status == Status.WORKING ? Math.round(batchGas * 20F / Config.BATCH_TICKS.get()) : 0;
    }

    /** Batches that fit into the digester at the same time. */
    public int maxBatches() {
        return Math.ceilDiv(volume, Config.BLOCKS_PER_BATCH.get());
    }

    public int batches() {
        return batches;
    }

    public int compostCount() {
        return count(compost);
    }

    @Override
    protected boolean run() {
        gas.setCapacity(gasCapacity(volume));
        boolean worked = digest();
        pushGas(gas);
        return worked;
    }

    /** Trash is taken in batches. A batch gives its gas bit by bit and exactly one compost at the end. */
    private boolean digest() {
        if (batches == 0 && !startBatches()) {
            return false;
        }
        long duration = Config.BATCH_TICKS.get();
        int produced = (int) (batchGas * (batchTicks + 1L) / duration - (long) batchGas * batchTicks / duration);
        if (!destroyGas && gas.getSpace() < produced) {
            status = Status.GAS_FULL;
            return false;
        }
        // Whatever does not fit is only possible with the switch on, and is meant to vanish.
        gas.fill(new FluidStack(ModFluids.BIOGAS.get(), produced), IFluidHandler.FluidAction.EXECUTE);
        status = Status.WORKING;
        if (++batchTicks >= duration) {
            addCompost(batches);
            batches = 0;
            batchGas = 0;
            batchTicks = 0;
        }
        setChanged();
        return true;
    }

    private void addCompost(int amount) {
        int max = ModItems.COMPOST.get().getDefaultMaxStackSize();
        for (int slot = 0; slot < COMPOST_SLOTS && amount > 0; slot++) {
            int before = compost.getStackInSlot(slot).getCount();
            int added = Math.min(amount, max - before);
            if (added > 0) {
                compost.setStackInSlot(slot, new ItemStack(ModItems.COMPOST.get(), before + added));
                amount -= added;
            }
        }
    }

    /** Fills as many batches as possible. Each takes just enough trash for one compost, mixed if necessary. */
    private boolean startBatches() {
        int limit = maxBatches();
        if (!destroyCompost) {
            int space = COMPOST_SLOTS * ModItems.COMPOST.get().getDefaultMaxStackSize() - compostCount();
            if (space <= 0) {
                status = Status.COMPOST_FULL;
                return false;
            }
            limit = Math.min(limit, space);
        }
        int needed = Config.BATCH_GAS.get();
        long available = 0;
        for (int slot = 0; slot < trash.getSlots(); slot++) {
            ItemStack stack = trash.getStackInSlot(slot);
            available += (long) GasValue.of(stack) * stack.getCount();
        }
        if (available < needed) {
            status = available == 0 ? Status.IDLE : Status.NEEDS_MORE;
            return false;
        }
        while (batches < limit && available >= needed) {
            int taken = takeBatch(needed);
            available -= taken;
            batchGas += taken;
            batches++;
        }
        batchTicks = 0;
        return true;
    }

    private int takeBatch(int needed) {
        int taken = 0;
        for (int slot = 0; slot < trash.getSlots() && taken < needed; slot++) {
            int value = GasValue.of(trash.getStackInSlot(slot));
            if (value == 0) {
                continue;
            }
            ItemStack used = consume(slot, Math.ceilDiv(needed - taken, value));
            taken += value * used.getCount();
        }
        return taken;
    }

    @Override
    protected void dropContents() {
        super.dropContents();
        drop(compost);
    }

    @Override
    protected void addPlantInfo(Consumer<Component> lines) {
        if (status == Status.WORKING) {
            lines.accept(InfoSource.info("producing", Transport.GAS.perSecond(gasPerSecond()), progress() + "%"));
        } else {
            lines.accept(Component.translatable("gui.biogenic.status." + status.name().toLowerCase(Locale.ROOT)));
        }
        lines.accept(InfoSource.info("batches", batches, maxBatches()));
        lines.accept(InfoSource.gas(gas.getFluidAmount(), gasCapacity(volume)));
        addTrashInfo("trash", lines);
        addCompostInfo(lines);
        if (destroyGas) {
            lines.accept(Component.translatable("gui.biogenic.destroy_gas", CommonComponents.OPTION_ON));
        }
        if (destroyCompost) {
            lines.accept(Component.translatable("gui.biogenic.destroy_compost", CommonComponents.OPTION_ON));
        }
    }

    private void addCompostInfo(Consumer<Component> lines) {
        lines.accept(InfoSource.info("compost", InfoSource.number(compostCount()), InfoSource.number(COMPOST_SLOTS * 64L)));
    }

    @Override
    void addPortInfo(PortBlockEntity port, Consumer<Component> lines) {
        if (port.transport() == Transport.GAS) {
            lines.accept(InfoSource.gas(gas.getFluidAmount(), gasCapacity(volume)));
        } else if (port.getBlockState().getValue(ItemPortBlock.OUTPUT)) {
            addCompostInfo(lines);
        } else {
            addTrashInfo("trash", lines);
        }
    }

    @Override
    IFluidHandler portGas() {
        return gasOutput;
    }

    @Override
    protected void award(ServerPlayer player) {
        ModTriggers.DIGESTER.get().trigger(player);
        if (structure.size() == MAX_VOLUME) {
            ModTriggers.BIGGEST_DIGESTER.get().trigger(player);
        }
    }

    @Override
    protected void onFormedChanged() {
        super.onFormedChanged();
        if (!isFormed()) {
            status = Status.IDLE;
        }
    }

    // --- Menu and saving ---

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.biogenic.digester");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new DigesterMenu(id, inventory, data, compost, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Compost", compost.serializeNBT(registries));
        tag.put("Gas", gas.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Batches", batches);
        tag.putInt("BatchGas", batchGas);
        tag.putInt("BatchTicks", batchTicks);
        tag.putBoolean("DestroyGas", destroyGas);
        tag.putBoolean("DestroyCompost", destroyCompost);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        load(compost, tag.getCompound("Compost"), registries);
        gas.readFromNBT(registries, tag.getCompound("Gas"));
        batches = tag.getInt("Batches");
        batchGas = tag.getInt("BatchGas");
        batchTicks = tag.getInt("BatchTicks");
        destroyGas = tag.getBoolean("DestroyGas");
        destroyCompost = tag.getBoolean("DestroyCompost");
    }

}
