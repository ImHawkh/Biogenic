package biogenic.machine;

import biogenic.Biogenic;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import org.jetbrains.annotations.Nullable;

/**
 * What an item is made of. Must never be more than its recipe needs. Data packs can change it with the metal_value
 * data map.
 */
public record MetalValue(Metal metal, int nuggets, List<Part> parts) {
    /** Values are counted in thousandths of a nugget, so damaged items lose nothing by rounding. */
    public static final long NUGGET = 1000;
    public static final long INGOT = 9 * NUGGET;

    /** Something that is not metal, like the stick of a sword. */
    public record Part(Item item, int count) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Part::item),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Part::count)
        ).apply(instance, Part::new));

        public ItemStack stack() {
            return new ItemStack(item, count);
        }
    }

    public static final Codec<MetalValue> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Metal.CODEC.fieldOf("metal").forGetter(MetalValue::metal),
            Codec.intRange(1, 9 * 63).fieldOf("nuggets").forGetter(MetalValue::nuggets),
            Part.CODEC.listOf(0, 2).optionalFieldOf("parts", List.of()).forGetter(MetalValue::parts)
    ).apply(instance, MetalValue::new));

    public static final DataMapType<Item, MetalValue> DATA_MAP = DataMapType
            .builder(Biogenic.id("metal_value"), Registries.ITEM, CODEC)
            .synced(CODEC, false)
            .build();

    public static void registerDataMap(RegisterDataMapTypesEvent event) {
        event.register(DATA_MAP);
    }

    @Nullable
    public static MetalValue of(ItemStack stack) {
        return stack.isEmpty() ? null : stack.getItemHolder().getData(DATA_MAP);
    }

    /** Metal in one item. The more it is damaged, the less is left. */
    public long amount(ItemStack stack, int percent) {
        long amount = nuggets * NUGGET * percent / 100;
        return stack.isDamageableItem()
                ? amount * Math.max(stack.getMaxDamage() - stack.getDamageValue(), 0) / stack.getMaxDamage() : amount;
    }
}
