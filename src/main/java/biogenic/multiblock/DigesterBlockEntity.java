package biogenic.multiblock;

import biogenic.Config;
import biogenic.GasValue;
import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.menu.DigesterMenu;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.registry.ModTriggers;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Hollow box, 3x3x3 to 7x7x10 blocks. Turns organic trash into biogas and compost. */
public class DigesterBlockEntity extends ControllerBlockEntity {
    /** Hollow blocks in the biggest digester. */
    public static final int MAX_VOLUME = 5 * 5 * 8;
    public static final int COMPOST_SLOTS = 3;
    private static final int FILL_STEPS = 64;
    private static final int ITEM_INTERVAL = 10;
    private static final int LISTED_ITEMS = 4;
    private static final BoxFinder FINDER = new BoxFinder(3, 7, 3, 10, 3, 7, false,
            state -> StructureScan.isWall(state) || PortBlock.is(state, Transport.ITEMS) || PortBlock.is(state, Transport.GAS),
            BlockState::isAir);

    public enum Status {
        IDLE, WORKING, GAS_FULL, COMPOST_FULL, NEEDS_MORE
    }

    /** One slot per hollow block. */
    private final ItemStackHandler trash = new ItemStackHandler(MAX_VOLUME) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot < volume && GasValue.of(stack) > 0;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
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
    private final IItemHandler trashInput = new InputOnly();

    private int volume;
    /** Batches being digested at the same time, 0 while waiting. */
    private int batches;
    /** Biogas of all current batches together. */
    private int batchGas;
    private int batchTicks;
    private boolean destroyGas;
    private boolean destroyCompost;
    private Status status = Status.IDLE;
    private int sentFill = -1;
    // Client only.
    private int shownFill;
    private BlockPos shownMin = BlockPos.ZERO;
    private BlockPos shownSize = BlockPos.ZERO;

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
        super(ModBlockEntities.DIGESTER.get(), pos, state);
    }

    public ItemStackHandler trash() {
        return trash;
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

    public int volume() {
        return volume;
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

    public int trashCount() {
        return count(trash);
    }

    public int compostCount() {
        return count(compost);
    }

    private static int count(IItemHandler handler) {
        int items = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            items += handler.getStackInSlot(slot).getCount();
        }
        return items;
    }

    @Override
    protected StructureScan scan() {
        BoxFinder.Result result = FINDER.find(level, worldPosition, getBlockState().getValue(ControllerBlock.FACING));
        // The hollow inside leaves room for only one complete box.
        BoxFinder.Box box = result.complete().isEmpty() ? result.closest() : result.complete().getFirst();
        List<BlockPos> ports = new ArrayList<>();
        boolean input = false;
        boolean gasPort = false;
        for (BlockPos cursor : BlockPos.betweenClosed(box.min(), box.max())) {
            BlockState state = level.getBlockState(cursor);
            if (!box.isWall(cursor)) {
                if (!state.isAir()) {
                    return StructureScan.failed(cursor, StructureScan.message("must_be_hollow"));
                }
            } else if (PortBlock.is(state, Transport.ITEMS) || PortBlock.is(state, Transport.GAS)) {
                if (isTaken(cursor)) {
                    return StructureScan.failed(cursor, StructureScan.message("port_taken"));
                }
                ports.add(cursor.immutable());
                input |= PortBlock.is(state, Transport.ITEMS) && !state.getValue(ItemPortBlock.OUTPUT);
                gasPort |= PortBlock.is(state, Transport.GAS);
            } else if (!StructureScan.isWall(state) && !cursor.equals(worldPosition)) {
                return StructureScan.failed(cursor, StructureScan.wrongBlock(level, cursor));
            }
        }
        if (!input) {
            return StructureScan.failed(worldPosition, StructureScan.message("needs_item_port"));
        }
        if (!gasPort) {
            return StructureScan.failed(worldPosition, StructureScan.message("needs_gas_port"));
        }
        return new StructureScan(null, box.min(), box.max(), box.innerVolume(), ports);
    }

    @Override
    protected boolean work() {
        volume = structure.size();
        gas.setCapacity(gasCapacity(volume));
        if (level.getGameTime() % ITEM_INTERVAL == 0) {
            moveItems();
        }
        boolean worked = digest();
        for (PortSide side : portSides(Transport.GAS)) {
            if (gas.isEmpty()) {
                break;
            }
            IFluidHandler target = level.getCapability(Capabilities.FluidHandler.BLOCK, side.pos(), side.side());
            if (target != null) {
                int amount = Math.min(gas.getFluidAmount(), side.port().left());
                int moved = target.fill(gas.getFluid().copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
                gas.drain(moved, IFluidHandler.FluidAction.EXECUTE);
                side.port().use(moved);
            }
        }
        syncFill();
        return worked;
    }

    /** Ports fetch trash from the inventories next to them and hand compost to them. */
    private void moveItems() {
        for (PortSide side : portSides(Transport.ITEMS)) {
            IItemHandler other = level.getCapability(Capabilities.ItemHandler.BLOCK, side.pos(), side.side());
            if (other == null) {
                continue;
            }
            boolean output = side.port().getBlockState().getValue(ItemPortBlock.OUTPUT);
            IItemHandler from = output ? compost : other;
            IItemHandler to = output ? other : trash;
            for (int slot = 0; slot < from.getSlots() && side.port().left() > 0; slot++) {
                ItemStack offered = from.extractItem(slot, side.port().left(), true);
                if (offered.isEmpty() || !output && GasValue.of(offered) == 0) {
                    continue;
                }
                int fits = offered.getCount() - ItemHandlerHelper.insertItemStacked(to, offered.copy(), true).getCount();
                if (fits > 0) {
                    ItemStack moving = from.extractItem(slot, fits, false);
                    int count = moving.getCount();
                    ItemStack rest = ItemHandlerHelper.insertItemStacked(to, moving, false);
                    side.port().use(count - rest.getCount());
                    // Only happens if the other inventory promised more room than it has.
                    if (!rest.isEmpty()) {
                        Containers.dropItemStack(level, side.pos().getX(), side.pos().getY() + 1, side.pos().getZ(), rest);
                    }
                }
            }
        }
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
            ItemStack used = trash.extractItem(slot, Math.ceilDiv(needed - taken, value), false);
            taken += value * used.getCount();
            if (used.hasCraftingRemainingItem()) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(),
                        used.getCraftingRemainingItem().copyWithCount(used.getCount()));
            }
        }
        return taken;
    }

    @Override
    protected void dropContents() {
        for (ItemStackHandler handler : List.of(trash, compost)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                        handler.getStackInSlot(slot));
                handler.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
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
        addItemInfo(false, lines);
        addItemInfo(true, lines);
        if (destroyGas) {
            lines.accept(Component.translatable("gui.biogenic.destroy_gas", CommonComponents.OPTION_ON));
        }
        if (destroyCompost) {
            lines.accept(Component.translatable("gui.biogenic.destroy_compost", CommonComponents.OPTION_ON));
        }
    }

    private void addItemInfo(boolean output, Consumer<Component> lines) {
        if (output) {
            lines.accept(InfoSource.info("compost", InfoSource.number(compostCount()), InfoSource.number(COMPOST_SLOTS * 64L)));
            return;
        }
        lines.accept(InfoSource.info("trash", InfoSource.number(trashCount()), InfoSource.number(volume * 64L)));
        Map<Item, Integer> items = new LinkedHashMap<>();
        for (int slot = 0; slot < trash.getSlots(); slot++) {
            ItemStack stack = trash.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                items.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        items.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).limit(LISTED_ITEMS)
                .forEach(entry -> lines.accept(InfoSource.info("item", InfoSource.number(entry.getValue()),
                        entry.getKey().getDescription())));
    }

    @Override
    void addPortInfo(PortBlockEntity port, Consumer<Component> lines) {
        if (port.transport() == Transport.GAS) {
            lines.accept(InfoSource.gas(gas.getFluidAmount(), gasCapacity(volume)));
        } else {
            addItemInfo(port.getBlockState().getValue(ItemPortBlock.OUTPUT), lines);
        }
    }

    @Override
    IItemHandler portItems(boolean output) {
        return output ? compost : trashInput;
    }

    @Override
    IFluidHandler portGas() {
        return gasOutput;
    }

    // --- Fill level behind the glass ---

    private void syncFill() {
        int items = trashCount();
        int fill = items == 0 ? 0 : Math.clamp((long) items * FILL_STEPS / (volume * 64L), 1, FILL_STEPS);
        if (fill != sentFill) {
            sentFill = fill;
            sendToTrackers(getUpdateTag(level.registryAccess()));
        }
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
        sentFill = -1;
        if (!isFormed()) {
            volume = 0;
            status = Status.IDLE;
            sendToTrackers(getUpdateTag(level.registryAccess()));
        }
    }

    @Override
    protected void writeClientData(CompoundTag tag) {
        tag.putInt("Fill", isFormed() ? Math.max(sentFill, 0) : 0);
        if (isFormed()) {
            tag.putLong("Min", structure.min().offset(1, 1, 1).asLong());
            tag.putLong("Size", structure.max().subtract(structure.min()).offset(-1, -1, -1).asLong());
        }
    }

    @Override
    protected void readClientData(CompoundTag tag) {
        if (tag.contains("Fill")) {
            shownFill = tag.getInt("Fill");
            shownMin = BlockPos.of(tag.getLong("Min"));
            shownSize = BlockPos.of(tag.getLong("Size"));
        }
    }

    /** Height of the trash in blocks. */
    public float shownHeight() {
        return shownFill * shownSize.getY() / (float) FILL_STEPS;
    }

    /** Lowest hollow block. */
    public BlockPos shownMin() {
        return shownMin;
    }

    /** Size of the hollow part. */
    public BlockPos shownSize() {
        return shownSize;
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
        tag.put("Trash", trash.serializeNBT(registries));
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
        load(trash, tag.getCompound("Trash"), registries);
        load(compost, tag.getCompound("Compost"), registries);
        gas.readFromNBT(registries, tag.getCompound("Gas"));
        batches = tag.getInt("Batches");
        batchGas = tag.getInt("BatchGas");
        batchTicks = tag.getInt("BatchTicks");
        destroyGas = tag.getBoolean("DestroyGas");
        destroyCompost = tag.getBoolean("DestroyCompost");
    }

    /** Worlds from an older version can store fewer slots, so the saved count is ignored. */
    private static void load(ItemStackHandler handler, CompoundTag saved, HolderLookup.Provider registries) {
        CompoundTag tag = saved.copy();
        tag.putInt("Size", handler.getSlots());
        handler.deserializeNBT(registries, tag);
    }

    /** Ports must not pull trash back out, and only see the slots this digester has room for. */
    private class InputOnly implements IItemHandler {
        @Override
        public int getSlots() {
            return volume;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return trash.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return trash.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return trash.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return trash.isItemValid(slot, stack);
        }
    }

    private record OutputOnly(FluidTank inner) implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return inner.getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return inner.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return inner.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return inner.drain(maxDrain, action);
        }
    }
}
