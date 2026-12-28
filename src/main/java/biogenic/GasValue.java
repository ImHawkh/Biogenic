package biogenic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import net.neoforged.neoforge.registries.datamaps.builtin.Compostable;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

/** How much biogas in mB a single item is worth. Data packs can change it with the gas_value data map. */
public record GasValue(int biogas) {
    public static final Codec<GasValue> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, 1_000_000).fieldOf("biogas").forGetter(GasValue::biogas)
    ).apply(instance, GasValue::new));

    public static final DataMapType<Item, GasValue> DATA_MAP = DataMapType
            .builder(Biogenic.id("gas_value"), Registries.ITEM, CODEC)
            .synced(CODEC, false)
            .build();

    static void registerDataMap(RegisterDataMapTypesEvent event) {
        event.register(DATA_MAP);
    }

    /** Returns 0 for everything that does not rot. */
    public static int of(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        GasValue value = stack.getItemHolder().getData(DATA_MAP);
        if (value != null) {
            return value.biogas();
        }
        // Plants from other mods work without any setup, as long as they can be composted.
        Compostable compostable = stack.getItemHolder().getData(NeoForgeDataMaps.COMPOSTABLES);
        if (compostable == null || compostable.chance() <= 0) {
            return 0;
        }
        return compostable.chance() <= 0.5F ? 500 : 1000;
    }
}
