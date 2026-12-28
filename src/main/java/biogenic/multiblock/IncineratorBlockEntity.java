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
    /** One fire for each group of this many hollow blocks. */
    private static final int BLOCKS_PER_FIRE = 20;
    private static final int ENERGY_PER_FIRE = 500_000;

    public enum Status {
        NO_FUEL, WORKING, ENERGY_FULL
    }

    private final FluidTank carbonDioxide = new FluidTank(gasCapacity(1), stack -> stack.is(ModFluids.CARBON_DIOXIDE.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final IFluidHandler gasOutput = new OutputOnly(carbonDioxide);
    private final EnergyBuffer energy = new EnergyBuffer(() -> energyCapacity(volume), this::setChanged);
    /** Energy that is still in the fuel burning right now. */
    private int fuel;
    /** Burned energy that was not enough for a whole mB of carbon dioxide yet. */
    private int smoke;
    private int energyPerTick;
    private Status status = Status.NO_FUEL;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            // Menu data is sent as 16 bit numbers, so bigger values are split.
            return switch (index) {
                case 0 -> carbonDioxide.getFluidAmount() & 0xFFFF;
                case 1 -> volume;
                case 2 -> status.ordinal();
                case 3 -> energyPerTick & 0xFFFF;
                case 4 -> energyPerTick >>> 16;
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
        super(ModBlockEntities.INCINERATOR.get(), pos, state, FINDER, Transport.ENERGY);
    }

    @Override
    protected int value(ItemStack stack) {
        return FuelValue.of(stack);
    }

    public static int gasCapacity(int volume) {
        return DigesterBlockEntity.gasCapacity(volume);
    }

    public static int energyCapacity(int volume) {
        return ENERGY_PER_FIRE * fires(volume);
    }

    private static int fires(int volume) {
        return Math.max(1, Math.ceilDiv(volume, BLOCKS_PER_FIRE));
    }

    /** Energy in FE per tick at full speed. */
    public static int maxEnergyPerTick(int volume) {
        return fires(volume) * Config.INCINERATOR_ENERGY.get();
    }

    public FluidTank carbonDioxide() {
        return carbonDioxide;
    }

    public int energy() {
        return energy.getEnergyStored();
    }

    public int energyPerTick() {
        return energyPerTick;
    }

    public Status status() {
        return status;
    }

    @Override
    protected boolean run() {
        carbonDioxide.setCapacity(gasCapacity(volume));
        energyPerTick = burn();
        pushEnergy(energy);
        pushGas(carbonDioxide);
        return energyPerTick > 0;
    }

    /** Returns the produced energy. */
    private int burn() {
        int limit = Math.min(maxEnergyPerTick(volume), energy.space());
        if (limit == 0) {
            status = Status.ENERGY_FULL;
            return 0;
        }
        for (int slot = 0; slot < trash.getSlots() && fuel < limit; slot++) {
            int value = value(trash.getStackInSlot(slot));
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
        energy.add(burned);
        int perGas = Config.ENERGY_PER_CARBON_DIOXIDE.get();
        smoke += burned;
        // Whatever does not fit escapes into the air.
        carbonDioxide.fill(new FluidStack(ModFluids.CARBON_DIOXIDE.get(), smoke / perGas), IFluidHandler.FluidAction.EXECUTE);
        smoke %= perGas;
        return burned;
    }

    @Override
    protected void onFormedChanged() {
        super.onFormedChanged();
        if (!isFormed()) {
            energyPerTick = 0;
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
            lines.accept(InfoSource.info("producing_max", Transport.ENERGY.perSecond(energyPerTick * 20L),
                    Transport.ENERGY.perSecond(maxEnergyPerTick(volume) * 20L)));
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
        tag.putInt("Fuel", fuel);
        tag.putInt("Smoke", smoke);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        carbonDioxide.readFromNBT(registries, tag.getCompound("CarbonDioxide"));
        energy.load(tag.getInt("Energy"));
        fuel = Math.max(tag.getInt("Fuel"), 0);
        smoke = Math.max(tag.getInt("Smoke"), 0);
    }
}
