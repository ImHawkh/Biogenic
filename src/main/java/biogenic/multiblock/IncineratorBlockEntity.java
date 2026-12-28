package biogenic.multiblock;

import biogenic.Config;
import biogenic.FuelValue;
import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.menu.IncineratorMenu;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModFluids;
import biogenic.registry.ModTriggers;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Hollow box, 3x3x3 to 7x7x10 blocks. Burns wood, wool and leather for energy and carbon dioxide. */
public class IncineratorBlockEntity extends HollowPlantBlockEntity {
    private static final BoxFinder FINDER = finder(Transport.ITEMS, Transport.ENERGY, Transport.GAS);

    public enum Status {
        NO_FUEL, WORKING, NO_ENERGY, GAS_FULL
    }

    /** Hollow blocks of a 5x5x5 incinerator, more do not improve the bonus. */
    private static final int BONUS_VOLUME = 27;

    private final FluidTank carbonDioxide = new FluidTank(gasCapacity(1), stack -> stack.is(ModFluids.CARBON_DIOXIDE.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final IFluidHandler gasOutput = new OutputOnly(carbonDioxide);
    private final EnergyBuffer energy = new EnergyBuffer(true, () -> energyCapacity(volume), this::setChanged);
    /** Carbon dioxide in mB that is still in the fuel burning right now. */
    private int fuel;
    private int gasPerTick;
    private Status status = Status.NO_FUEL;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            // Menu data is sent as 16 bit numbers, so bigger values are split.
            return switch (index) {
                case 0 -> carbonDioxide.getFluidAmount() & 0xFFFF;
                case 1 -> volume;
                case 2 -> status.ordinal();
                case 3 -> gasPerTick & 0xFFFF;
                case 4 -> gasPerTick >>> 16;
                case 5 -> carbonDioxide.getFluidAmount() >>> 16;
                case 6 -> energy.getEnergyStored() & 0xFFFF;
                case 7 -> energy.getEnergyStored() >>> 16;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return IncineratorMenu.DATA_COUNT;
        }
    };

    public IncineratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INCINERATOR.get(), pos, state, FINDER, Transport.GAS, Transport.ENERGY);
    }

    @Override
    protected int value(ItemStack stack) {
        return FuelValue.of(stack);
    }

    public static int gasCapacity(int volume) {
        return DigesterBlockEntity.gasCapacity(volume);
    }

    public static int energyCapacity(int volume) {
        return 475_000 + 25_000 * Math.max(volume, 1);
    }

    /** Carbon dioxide in mB per tick at full speed. */
    public static int maxGasPerTick(int volume) {
        return Config.INCINERATOR_GAS.get() + Math.max(volume - 1, 0) * Config.INCINERATOR_EXTRA_GAS.get();
    }

    public FluidTank carbonDioxide() {
        return carbonDioxide;
    }

    public int energy() {
        return energy.getEnergyStored();
    }

    public int gasPerTick() {
        return gasPerTick;
    }

    public Status status() {
        return status;
    }

    @Override
    protected boolean run() {
        carbonDioxide.setCapacity(gasCapacity(volume));
        gasPerTick = burn();
        pushGas(carbonDioxide);
        return gasPerTick > 0;
    }

    /** Carbon dioxide in mB out of fuel with the given value. A bigger incinerator wastes less. */
    public static int gasOf(int value, int volume) {
        long bonus = (long) value * Config.INCINERATOR_BONUS.get() * Math.clamp(volume - 1, 0, BONUS_VOLUME - 1) / (100L * (BONUS_VOLUME - 1));
        return (int) Math.min(value + bonus, 1_000_000_000);
    }

    /** Returns the produced carbon dioxide. Without room or energy the fuel is kept. */
    private int burn() {
        if (fuel == 0 && trashCount() == 0) {
            status = Status.NO_FUEL;
            return 0;
        }
        int cost = Config.INCINERATOR_ENERGY.get();
        int limit = Math.min(maxGasPerTick(volume), carbonDioxide.getSpace());
        if (limit <= 0) {
            status = Status.GAS_FULL;
            return 0;
        }
        if (cost > 0) {
            limit = Math.min(limit, energy.getEnergyStored() / cost);
        }
        if (limit == 0) {
            status = Status.NO_ENERGY;
            return 0;
        }
        for (int slot = 0; slot < trash.getSlots() && fuel < limit; slot++) {
            int value = gasOf(value(trash.getStackInSlot(slot)), volume);
            if (value > 0) {
                fuel += value * consume(slot, Math.ceilDiv(limit - fuel, value)).getCount();
            }
        }
        int burned = Math.min(limit, fuel);
        if (burned == 0) {
            status = Status.NO_FUEL;
            return 0;
        }
        status = Status.WORKING;
        fuel -= burned;
        energy.use(burned * cost);
        carbonDioxide.fill(new FluidStack(ModFluids.CARBON_DIOXIDE.get(), burned), IFluidHandler.FluidAction.EXECUTE);
        return burned;
    }

    @Override
    protected void onFormedChanged() {
        super.onFormedChanged();
        if (!isFormed()) {
            gasPerTick = 0;
            status = Status.NO_FUEL;
        }
    }

    @Override
    protected void award(ServerPlayer player) {
        ModTriggers.INCINERATOR.get().trigger(player);
    }

    @Override
    protected void addPlantInfo(Consumer<Component> lines) {
        if (status == Status.WORKING) {
            lines.accept(InfoSource.info("producing_max", Transport.GAS.perSecond(gasPerTick * 20L),
                    Transport.GAS.perSecond(maxGasPerTick(volume) * 20L)));
            lines.accept(InfoSource.info("using", Transport.ENERGY.perSecond(gasPerTick * 20L * Config.INCINERATOR_ENERGY.get())));
        } else {
            lines.accept(Component.translatable("gui.biogenic.status." + status.name().toLowerCase(Locale.ROOT)));
        }
        lines.accept(InfoSource.energy(energy(), energyCapacity(volume)));
        lines.accept(InfoSource.carbonDioxide(carbonDioxide.getFluidAmount(), gasCapacity(volume)));
        addTrashInfo("fuel", lines);
    }

    @Override
    void addPortInfo(PortBlockEntity port, Consumer<Component> lines) {
        switch (port.transport()) {
            case GAS -> lines.accept(InfoSource.carbonDioxide(carbonDioxide.getFluidAmount(), gasCapacity(volume)));
            case ENERGY -> lines.accept(InfoSource.energy(energy(), energyCapacity(volume)));
            case ITEMS -> {
                if (!port.getBlockState().getValue(ItemPortBlock.OUTPUT)) {
                    addTrashInfo("fuel", lines);
                }
            }
        }
    }

    @Override
    IFluidHandler portGas() {
        return gasOutput;
    }

    @Override
    IEnergyStorage portEnergy() {
        return energy;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.biogenic.incinerator");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new IncineratorMenu(id, inventory, data, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("CarbonDioxide", carbonDioxide.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Energy", energy());
        tag.putInt("Burning", fuel);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        carbonDioxide.readFromNBT(registries, tag.getCompound("CarbonDioxide"));
        energy.load(tag.getInt("Energy"));
        fuel = Math.max(tag.getInt("Burning"), 0);
    }
}
