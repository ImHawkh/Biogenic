package biogenic.multiblock;

import java.util.function.IntSupplier;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Energy of a plant. The outside can only take what the plant makes, or only give what it needs. */
final class EnergyBuffer implements IEnergyStorage {
    private final boolean input;
    private final IntSupplier capacity;
    private final Runnable changed;
    private int amount;

    EnergyBuffer(boolean input, IntSupplier capacity, Runnable changed) {
        this.input = input;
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

    void use(int used) {
        amount -= used;
        changed.run();
    }

    void load(int saved) {
        amount = Math.max(saved, 0);
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        int received = input ? Math.clamp(toReceive, 0, space()) : 0;
        if (!simulate && received > 0) {
            add(received);
        }
        return received;
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        int extracted = input ? 0 : Math.clamp(toExtract, 0, amount);
        if (!simulate && extracted > 0) {
            use(extracted);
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
        return !input;
    }

    @Override
    public boolean canReceive() {
        return input;
    }
}
