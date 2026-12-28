package biogenic.registry;

import biogenic.Biogenic;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModFluids {
    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Biogenic.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Biogenic.MOD_ID);

    /** Negative density marks the fluid as a gas. */
    public static final DeferredHolder<FluidType, FluidType> BIOGAS_TYPE = FLUID_TYPES.register("biogas",
            () -> new FluidType(FluidType.Properties.create().density(-500).viscosity(200)));

    public static final DeferredHolder<Fluid, FlowingFluid> BIOGAS =
            FLUIDS.register("biogas", () -> new BaseFlowingFluid.Source(properties()));
    public static final DeferredHolder<Fluid, FlowingFluid> FLOWING_BIOGAS =
            FLUIDS.register("flowing_biogas", () -> new BaseFlowingFluid.Flowing(properties()));

    // No block and no bucket: biogas only exists in tanks and pipes.
    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(BIOGAS_TYPE, BIOGAS, FLOWING_BIOGAS);
    }

    private ModFluids() {
    }
}
