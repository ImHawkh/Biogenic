package biogenic;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** What a pipe or port moves. */
public enum Transport {
    ITEMS("gui.biogenic.items_per_second"), GAS("gui.biogenic.gas_per_second"), ENERGY("gui.biogenic.energy_per_tick");

    private final String unit;

    Transport(String unit) {
        this.unit = unit;
    }

    /** Items count per second, everything else per tick. */
    public int limit(Tier tier) {
        return switch (this) {
            case ITEMS -> tier.items();
            case GAS -> tier.gas();
            case ENERGY -> tier.energy();
        };
    }

    public int period() {
        return this == ITEMS ? 20 : 1;
    }

    /** Text for an amount per second. Energy is shown per tick, like in every other mod. */
    public Component perSecond(long amount) {
        return Component.translatable(unit, shown(amount));
    }

    /** The number for {@link #perSecond} without its unit. */
    public String shown(long amountPerSecond) {
        return String.format(Locale.ROOT, "%,d", this == ENERGY ? amountPerSecond / 20 : amountPerSecond);
    }

    /** Text for the limit of a pipe or port. */
    public Component limitText(int limit) {
        return perSecond(limit * 20L / period());
    }
}
