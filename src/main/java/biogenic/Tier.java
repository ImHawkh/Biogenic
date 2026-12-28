package biogenic;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** Tier of a pipe, cable, port or shredder. Transport moves four times as much with each tier. */
public enum Tier implements StringRepresentable {
    BASIC(1), ADVANCED(4), ELITE(16);

    private final int factor;

    Tier(int factor) {
        this.factor = factor;
    }

    /** mB per tick */
    public int gas() {
        return Config.GAS_THROUGHPUT.get() * factor;
    }

    /** FE per tick */
    public int energy() {
        return Config.ENERGY_THROUGHPUT.get() * factor;
    }

    /** Items per second */
    public int items() {
        return Config.ITEM_THROUGHPUT.get() * factor;
    }

    /** How many times faster a shredder works. */
    public int speed() {
        return ordinal() + 1;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Pipe thickness in pixels. */
    public int thickness() {
        return 6 + 2 * ordinal();
    }
}
