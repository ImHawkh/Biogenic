package biogenic.registry;

import biogenic.Biogenic;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** All of them reuse sounds of the game, see sounds.json. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Biogenic.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> DIGESTER = register("block.digester.rot");
    public static final DeferredHolder<SoundEvent, SoundEvent> POWER_PLANT = register("block.power_plant.burn");
    public static final DeferredHolder<SoundEvent, SoundEvent> INCINERATOR = register("block.incinerator.burn");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLANT_COMPLETE = register("block.plant.complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHREDDER = register("block.shredder.shred");
    public static final DeferredHolder<SoundEvent, SoundEvent> DISMANTLER = register("block.dismantler.dismantle");
    public static final DeferredHolder<SoundEvent, SoundEvent> METAL_RECYCLER = register("block.metal_recycler.melt");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIAMOND_PRESS = register("block.diamond_press.press");
    public static final DeferredHolder<SoundEvent, SoundEvent> GROWTH_CHAMBER = register("block.growth_chamber.grow");
    public static final DeferredHolder<SoundEvent, SoundEvent> COLLECTOR = register("block.waste_collector.collect");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, SoundEvent::createVariableRangeEvent);
    }

    private ModSounds() {
    }
}
