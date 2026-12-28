package biogenic.multiblock;

import java.util.function.IntSupplier;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Energy made by a plant. The outside can only take it. */
final class EnergyBuffer implements IEnergyStorage {
    private final IntSupplier capacity;
    private final Runnable changed;
    private int amount;

    EnergyBuffer(IntSupplier capacity, Runnable changed) {
        this.capacity = capacity;
        this.changed = changed;
    }

    /** Free room. A plant that got smaller can hold more than it has room for. */
    int space() {
        return Math.max(0, capacity.getAsInt() - amount);
    }

    void add(int produced) {
        amount += produced;
        changed.run();
    }

    void load(int saved) {
        amount = Math.max(saved, 0);
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        int extracted = Math.clamp(toExtract, 0, amount);
        if (!simulate && extracted > 0) {
            amount -= extracted;
            changed.run();
        }
        return extracted;
    }

    @Override
    public int getEnergyStored() {
        return amount;
    }

    @Override
    public int getMaxEnergyStored() {
        return capacity.getAsInt();
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return false;
    }
}
