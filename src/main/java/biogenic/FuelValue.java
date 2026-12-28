package biogenic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** How much energy in FE a single item gives in the incinerator. Data packs can change it with the fuel_value data map. */
public record FuelValue(int energy) {
    public static final Codec<FuelValue> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, 100_000_000).fieldOf("energy").forGetter(FuelValue::energy)
    ).apply(instance, FuelValue::new));

    public static final DataMapType<Item, FuelValue> DATA_MAP = DataMapType
            .builder(Biogenic.id("fuel_value"), Registries.ITEM, CODEC)
            .synced(CODEC, false)
            .build();

    static void registerDataMap(RegisterDataMapTypesEvent event) {
        event.register(DATA_MAP);
    }

    /** Returns 0 for everything that does not burn. */
    public static int of(ItemStack stack) {
        FuelValue value = stack.isEmpty() ? null : stack.getItemHolder().getData(DATA_MAP);
        return value == null ? 0 : value.energy();
    }
}
