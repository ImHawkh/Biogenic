package biogenic.multiblock;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.menu.PowerPlantMenu;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModFluids;
import biogenic.registry.ModTriggers;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Box, 3x2x2 to 7x7x5 blocks. Burns biogas and pushes energy out of its energy ports. */
public class PowerPlantBlockEntity extends ControllerBlockEntity {
    private static final int GAS_PER_SIZE = 10_000;
    private static final int ENERGY_PER_SIZE = 500_000;
    private static final BoxFinder FINDER = new BoxFinder(3, 7, 2, 5, 2, 7, true, PowerPlantBlockEntity::isPart,
            state -> state.isAir() || isPart(state));

    private final FluidTank gas = new FluidTank(GAS_PER_SIZE, stack -> stack.is(ModFluids.BIOGAS.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    /** Flywheels times depth, 0 while incomplete. */
    private int size;
    private int energy;
    private int energyPerTick;
    private final IFluidHandler gasInput = new InputOnly(gas);
    private final IEnergyStorage energyOutput = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            int extracted = Math.clamp(toExtract, 0, energy);
            if (!simulate && extracted > 0) {
                energy -= extracted;
                setChanged();
            }
            return extracted;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return energyCapacity(size);
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    };

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            // Menu data is sent as 16 bit numbers, so bigger values are split.
            return switch (index) {
                case 0 -> gas.getFluidAmount() & 0xFFFF;
                case 1 -> energy & 0xFFFF;
                case 2 -> energy >>> 16;
                case 3 -> energyPerTick & 0xFFFF;
                case 4 -> energyPerTick >>> 16;
                case 5 -> gas.getFluidAmount() >>> 16;
                case 6 -> size;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return PowerPlantMenu.DATA_COUNT;
        }
    };

    public PowerPlantBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POWER_PLANT.get(), pos, state);
    }

    public FluidTank gas() {
        return gas;
    }

    public static int gasCapacity(int size) {
        return GAS_PER_SIZE * Math.max(size, 1);
    }

    public static int energyCapacity(int size) {
        return ENERGY_PER_SIZE * Math.max(size, 1);
    }

    public int size() {
        return size;
    }

    public int energyPerTick() {
        return energyPerTick;
    }

    public int energy() {
        return energy;
    }

    /** The biggest complete box wins. */
    @Override
    protected StructureScan scan() {
        BoxFinder.Result result = FINDER.find(level, worldPosition, getBlockState().getValue(ControllerBlock.FACING));
        if (result.complete().isEmpty()) {
            return checkBox(result.closest());
        }
        StructureScan first = null;
        for (BoxFinder.Box box : result.complete()) {
            StructureScan scan = checkBox(box);
            // A smaller box only helps if it leaves out a port of the plant next door.
            if (scan.problem() == null || !isTaken(scan.problem().pos())) {
                return scan;
            }
            first = first == null ? scan : first;
        }
        return first;
    }

    private static boolean isPart(BlockState state) {
        return StructureScan.isWall(state) || PortBlock.is(state, Transport.GAS) || PortBlock.is(state, Transport.ENERGY)
                || state.is(ModBlocks.FLYWHEEL);
    }

    private StructureScan checkBox(BoxFinder.Box box) {
        Direction facing = getBlockState().getValue(ControllerBlock.FACING);
        List<BlockPos> ports = new ArrayList<>();
        int flywheels = 0;
        boolean gasPort = false;
        boolean energyPort = false;
        for (BlockPos cursor : BlockPos.betweenClosed(box.min(), box.max())) {
            if (cursor.equals(worldPosition)) {
                continue;
            }
            BlockState state = level.getBlockState(cursor);
            if (!isPart(state) && !(state.isAir() && !box.isWall(cursor))) {
                return StructureScan.failed(cursor, StructureScan.wrongBlock(level, cursor));
            }
            if (state.is(ModBlocks.FLYWHEEL)) {
                boolean inFront = cursor.get(facing.getAxis()) == worldPosition.get(facing.getAxis());
                if (!inFront) {
                    return StructureScan.failed(cursor, StructureScan.message("flywheel_front"));
                }
                flywheels++;
                ports.add(cursor.immutable());
            } else if (state.getBlock() instanceof PortBlock && box.isWall(cursor)) {
                if (isTaken(cursor)) {
                    return StructureScan.failed(cursor, StructureScan.message("port_taken"));
                }
                ports.add(cursor.immutable());
                gasPort |= PortBlock.is(state, Transport.GAS);
                energyPort |= PortBlock.is(state, Transport.ENERGY);
            }
        }
        if (flywheels == 0) {
            return StructureScan.failed(worldPosition, StructureScan.message("needs_flywheel"));
        }
        if (!gasPort) {
            return StructureScan.failed(worldPosition, StructureScan.message("needs_gas_port"));
        }
        if (!energyPort) {
            return StructureScan.failed(worldPosition, StructureScan.message("needs_energy_port"));
        }
        return new StructureScan(null, box.min(), box.max(), flywheels * (box.depth() - 1), ports);
    }

    @Override
    protected boolean work() {
        int perGas = Config.ENERGY_PER_GAS.get();
        size = structure.size();
        gas.setCapacity(gasCapacity(size));
        int maxBurn = size * Config.BURN_RATE.get();
        int burn = Math.min(maxBurn, gas.getFluidAmount());
        // A plant that got smaller can hold more energy than it has room for.
        burn = Math.clamp((energyCapacity(size) - energy) / perGas, 0, burn);
        energyPerTick = burn * perGas;
        if (burn > 0) {
            gas.drain(burn, IFluidHandler.FluidAction.EXECUTE);
            energy += energyPerTick;
            setChanged();
        }
        for (PortSide side : portSides(Transport.ENERGY)) {
            if (energy == 0) {
                break;
            }
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, side.pos(), side.side());
            if (target != null && target.canReceive()) {
                int moved = target.receiveEnergy(Math.min(energy, side.port().left()), false);
                energyOutput.extractEnergy(moved, false);
                side.port().use(moved);
            }
        }
        updateFlywheel(burn / (float) maxBurn);
        return burn > 0;
    }

    private void updateFlywheel(float speed) {
        for (BlockPos pos : structure.ports()) {
            if (level.getBlockEntity(pos) instanceof FlywheelBlockEntity flywheel) {
                flywheel.setSpeed(speed);
            }
        }
    }

    @Override
    protected void award(ServerPlayer player) {
        ModTriggers.POWER_PLANT.get().trigger(player);
    }

    @Override
    protected void onFormedChanged() {
        if (!isFormed()) {
            energyPerTick = 0;
            size = 0;
        }
    }

    @Override
    protected void dropContents() {
    }

    @Override
    protected void addPlantInfo(Consumer<Component> lines) {
        lines.accept(InfoSource.info("producing_max", Transport.ENERGY.perSecond(energyPerTick * 20L),
                Transport.ENERGY.perSecond(20L * size * Config.BURN_RATE.get() * Config.ENERGY_PER_GAS.get())));
        lines.accept(InfoSource.gas(gas.getFluidAmount(), gasCapacity(size)));
        lines.accept(InfoSource.energy(energy, energyCapacity(size)));
    }

    @Override
    void addPortInfo(PortBlockEntity port, Consumer<Component> lines) {
        lines.accept(port.transport() == Transport.GAS ? InfoSource.gas(gas.getFluidAmount(), gasCapacity(size))
                : InfoSource.energy(energy, energyCapacity(size)));
    }

    @Override
    IFluidHandler portGas() {
        return gasInput;
    }

    @Override
    IEnergyStorage portEnergy() {
        return energyOutput;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.biogenic.power_plant");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new PowerPlantMenu(id, inventory, data, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Gas", gas.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Energy", energy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        gas.readFromNBT(registries, tag.getCompound("Gas"));
        energy = Math.max(tag.getInt("Energy"), 0);
    }

    private record InputOnly(FluidTank inner) implements IFluidHandler {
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
            return inner.isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return inner.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }
}
