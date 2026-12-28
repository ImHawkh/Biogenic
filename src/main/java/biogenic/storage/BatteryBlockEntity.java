package biogenic.storage;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

public class BatteryBlockEntity extends StorageBlockEntity {
    public BatteryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BATTERY.get(), pos, state);
    }

    @Override
    public int capacity() {
        return Config.BATTERY_CAPACITY.get();
    }

    @Override
    protected DataComponentType<Integer> component() {
        return ModComponents.ENERGY.get();
    }

    @Override
    protected int push(int amount, BlockPos target, Direction side) {
        IEnergyStorage handler = level.getCapability(Capabilities.EnergyStorage.BLOCK, target, side);
        return handler == null || !handler.canReceive() ? 0 : handler.receiveEnergy(amount, false);
    }

    @Override
    protected Component text() {
        return InfoSource.energy(amount(), capacity());
    }

    public IEnergyStorage handler(@Nullable Direction side) {
        return new Access(this, side);
    }

    private record Access(BatteryBlockEntity battery, @Nullable Direction side) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return canReceive() ? battery.insert(toReceive, simulate) : 0;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return canExtract() ? battery.extract(toExtract, simulate) : 0;
        }

        @Override
        public int getEnergyStored() {
            return battery.amount();
        }

        @Override
        public int getMaxEnergyStored() {
            return battery.capacity();
        }

        @Override
        public boolean canExtract() {
            return !battery.isRemoved() && battery.gives(side);
        }

        @Override
        public boolean canReceive() {
            return !battery.isRemoved() && battery.takes(side);
        }
    }
}
