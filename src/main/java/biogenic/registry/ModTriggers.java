package biogenic.registry;

import biogenic.Biogenic;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Advancements for finished plants. */
public final class ModTriggers {
    public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, Biogenic.MOD_ID);

    public static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> DIGESTER =
            TRIGGERS.register("digester_complete", () -> new PlayerTrigger());
    public static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> BIGGEST_DIGESTER =
            TRIGGERS.register("biggest_digester_complete", () -> new PlayerTrigger());
    public static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> POWER_PLANT =
            TRIGGERS.register("power_plant_complete", () -> new PlayerTrigger());
    public static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> INCINERATOR =
            TRIGGERS.register("incinerator_complete", () -> new PlayerTrigger());

    private ModTriggers() {
    }
}
