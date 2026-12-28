package biogenic.registry;

import biogenic.Biogenic;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Biogenic.MOD_ID);

    /** What a filter in the scanner accepts besides its own item. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> MATCH =
            COMPONENTS.registerComponentType("match", builder -> builder.persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Contents of a packed up gas tank in mB. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GAS = amount("gas");
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CARBON_DIOXIDE = amount("carbon_dioxide");
    /** Contents of a packed up battery in FE. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY = amount("energy");

    private static DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> amount(String name) {
        return COMPONENTS.registerComponentType(name, builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT)
                .networkSynchronized(ByteBufCodecs.VAR_INT));
    }

    private ModComponents() {
    }
}
