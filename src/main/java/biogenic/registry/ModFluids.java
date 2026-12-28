package biogenic.registry;

import biogenic.Biogenic;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModFluids {
    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Biogenic.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Biogenic.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> BIOGAS_TYPE = gas("biogas");
    public static final DeferredHolder<Fluid, FlowingFluid> BIOGAS =
            FLUIDS.register("biogas", () -> new BaseFlowingFluid.Source(biogas()));
    public static final DeferredHolder<Fluid, FlowingFluid> FLOWING_BIOGAS =
            FLUIDS.register("flowing_biogas", () -> new BaseFlowingFluid.Flowing(biogas()));

    public static final DeferredHolder<FluidType, FluidType> CARBON_DIOXIDE_TYPE = gas("carbon_dioxide");
    public static final DeferredHolder<Fluid, FlowingFluid> CARBON_DIOXIDE =
            FLUIDS.register("carbon_dioxide", () -> new BaseFlowingFluid.Source(carbonDioxide()));
    public static final DeferredHolder<Fluid, FlowingFluid> FLOWING_CARBON_DIOXIDE =
            FLUIDS.register("flowing_carbon_dioxide", () -> new BaseFlowingFluid.Flowing(carbonDioxide()));

    /** Negative density marks the fluid as a gas. */
    private static DeferredHolder<FluidType, FluidType> gas(String name) {
        return FLUID_TYPES.register(name, () -> new FluidType(FluidType.Properties.create().density(-500).viscosity(200)));
    }

    // No blocks and no buckets: gases only exist in tanks and pipes.
    private static BaseFlowingFluid.Properties biogas() {
        return new BaseFlowingFluid.Properties(BIOGAS_TYPE, BIOGAS, FLOWING_BIOGAS);
    }

    private static BaseFlowingFluid.Properties carbonDioxide() {
        return new BaseFlowingFluid.Properties(CARBON_DIOXIDE_TYPE, CARBON_DIOXIDE, FLOWING_CARBON_DIOXIDE);
    }

    /** Gases that pipes and tanks take. */
    public static boolean isGas(FluidStack stack) {
        return stack.is(BIOGAS.get()) || stack.is(CARBON_DIOXIDE.get());
    }

    private ModFluids() {
    }
}
