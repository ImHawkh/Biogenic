package biogenic.machine;

import biogenic.registry.ModItems;
import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** Metals that can be won back. One scrap melts down to one ingot. */
public enum Metal implements StringRepresentable {
    IRON(Items.IRON_INGOT, Items.IRON_NUGGET), GOLD(Items.GOLD_INGOT, Items.GOLD_NUGGET), COPPER(Items.COPPER_INGOT, null);

    public static final Codec<Metal> CODEC = StringRepresentable.fromEnum(Metal::values);

    private final Item ingot;
    @Nullable
    private final Item nugget;

    Metal(Item ingot, @Nullable Item nugget) {
        this.ingot = ingot;
        this.nugget = nugget;
    }

    public Item ingot() {
        return ingot;
    }

    @Nullable
    public Item nugget() {
        return nugget;
    }

    public Item scrap() {
        return ModItems.SCRAPS.get(this).get();
    }

    @Nullable
    public static Metal ofScrap(ItemStack stack) {
        for (Metal metal : values()) {
            if (stack.is(metal.scrap())) {
                return metal;
            }
        }
        return null;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
