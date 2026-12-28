package biogenic;

import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/** Block entity that can describe itself in a few lines. Shown by overlay mods like Jade. */
public interface InfoSource {
    /** Only called on the server. */
    void addInfo(Consumer<Component> lines);

    static Component info(String key, Object... args) {
        return Component.translatable("info.biogenic." + key, args);
    }

    static Component gas(long amount, long capacity) {
        return Component.translatable("gui.biogenic.gas", number(amount), number(capacity));
    }

    static Component carbonDioxide(long amount, long capacity) {
        return Component.translatable("gui.biogenic.carbon_dioxide", number(amount), number(capacity));
    }

    static Component energy(long amount, long capacity) {
        return Component.translatable("gui.biogenic.energy", number(amount), number(capacity));
    }

    /** Flow through a pipe or port, averaged over the last second. */
    static Component flow(Transport transport, long movedPerSecond, int limit) {
        return info("flow", transport.shown(movedPerSecond), transport.limitText(limit));
    }

    static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
