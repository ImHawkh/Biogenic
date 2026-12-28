package biogenic.registry;

import biogenic.Biogenic;
import biogenic.Tier;
import biogenic.Transport;
import biogenic.conveyor.CollectorBlock;
import biogenic.conveyor.ConveyorBlock;
import biogenic.conveyor.ScannerBlock;
import biogenic.multiblock.DigesterControllerBlock;
import biogenic.multiblock.FlywheelBlock;
import biogenic.multiblock.IncineratorControllerBlock;
import biogenic.multiblock.ItemPortBlock;
import biogenic.multiblock.PlantCasingBlock;
import biogenic.multiblock.PlantGlassBlock;
import biogenic.multiblock.PortBlock;
import biogenic.multiblock.PowerPlantControllerBlock;
import biogenic.network.PipeBlock;
import biogenic.machine.DiamondPressBlockEntity;
import biogenic.machine.GrowthChamberBlockEntity;
import biogenic.machine.MachineBlock;
import biogenic.machine.MetalBlockEntity;
import biogenic.machine.ShredderBlockEntity;
import biogenic.storage.BatteryBlockEntity;
import biogenic.storage.GasTankBlock;
import biogenic.storage.StorageBlock;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Biogenic.MOD_ID);

    public static final DeferredBlock<PlantCasingBlock> PLANT_CASING =
            BLOCKS.registerBlock("plant_casing", PlantCasingBlock::new, machine());
    public static final DeferredBlock<PlantGlassBlock> PLANT_GLASS =
            BLOCKS.registerBlock("plant_glass", PlantGlassBlock::new, machine().sound(SoundType.GLASS).noOcclusion()
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isRedstoneConductor((state, level, pos) -> false));
    public static final DeferredBlock<DigesterControllerBlock> DIGESTER_CONTROLLER =
            BLOCKS.registerBlock("digester_controller", DigesterControllerBlock::new, machine());
    public static final DeferredBlock<PowerPlantControllerBlock> POWER_PLANT_CONTROLLER =
            BLOCKS.registerBlock("power_plant_controller", PowerPlantControllerBlock::new, machine());
    public static final DeferredBlock<IncineratorControllerBlock> INCINERATOR_CONTROLLER =
            BLOCKS.registerBlock("incinerator_controller", IncineratorControllerBlock::new, machine());
    public static final DeferredBlock<FlywheelBlock> FLYWHEEL =
            BLOCKS.registerBlock("flywheel", FlywheelBlock::new, machine().noOcclusion());
    public static final Map<Tier, DeferredBlock<ItemPortBlock>> ITEM_PORTS =
            tiers("item_port", (tier, properties) -> new ItemPortBlock(tier, properties), machine());
    public static final Map<Tier, DeferredBlock<PortBlock>> GAS_PORTS =
            tiers("gas_port", (tier, properties) -> new PortBlock(Transport.GAS, tier, properties), machine());
    public static final Map<Tier, DeferredBlock<PortBlock>> ENERGY_PORTS =
            tiers("energy_port", (tier, properties) -> new PortBlock(Transport.ENERGY, tier, properties), machine());
    public static final Map<Tier, DeferredBlock<PipeBlock>> GAS_PIPES =
            tiers("gas_pipe", (tier, properties) -> new PipeBlock(Transport.GAS, tier, properties),
                    machine().strength(1.5F).noOcclusion());
    public static final Map<Tier, DeferredBlock<PipeBlock>> POWER_CABLES =
            tiers("power_cable", (tier, properties) -> new PipeBlock(Transport.ENERGY, tier, properties),
                    machine().strength(1.0F).noOcclusion());

    public static final DeferredBlock<ConveyorBlock> CONVEYOR_BELT =
            BLOCKS.registerBlock("conveyor_belt", ConveyorBlock::new, machine().strength(1.0F).noOcclusion());
    public static final DeferredBlock<ScannerBlock> WASTE_SCANNER =
            BLOCKS.registerBlock("waste_scanner", ScannerBlock::new, machine().strength(1.5F).noOcclusion());
    public static final DeferredBlock<CollectorBlock> WASTE_COLLECTOR =
            BLOCKS.registerBlock("waste_collector", CollectorBlock::new, machine());

    public static final DeferredBlock<MachineBlock> SHREDDER =
            BLOCKS.registerBlock("shredder", properties -> new MachineBlock(ShredderBlockEntity::new, properties), machine());
    public static final DeferredBlock<MachineBlock> DISMANTLER =
            BLOCKS.registerBlock("dismantler", properties -> new MachineBlock(MetalBlockEntity::dismantler, properties), machine());
    public static final DeferredBlock<MachineBlock> METAL_RECYCLER =
            BLOCKS.registerBlock("metal_recycler", properties -> new MachineBlock(MetalBlockEntity::recycler, properties), machine());
    public static final DeferredBlock<MachineBlock> DIAMOND_PRESS =
            BLOCKS.registerBlock("diamond_press", properties -> new MachineBlock(DiamondPressBlockEntity::new, properties), machine());
    public static final DeferredBlock<MachineBlock> GROWTH_CHAMBER =
            BLOCKS.registerBlock("growth_chamber", properties -> new MachineBlock(GrowthChamberBlockEntity::new, properties), machine());
    public static final DeferredBlock<GasTankBlock> GAS_TANK =
            BLOCKS.registerBlock("gas_tank", GasTankBlock::new, machine());
    public static final DeferredBlock<StorageBlock> BATTERY =
            BLOCKS.registerBlock("battery", properties -> new StorageBlock(BatteryBlockEntity::new, properties), machine());

    public static final DeferredBlock<ItemPortBlock> ITEM_PORT = ITEM_PORTS.get(Tier.BASIC);
    public static final DeferredBlock<PortBlock> GAS_PORT = GAS_PORTS.get(Tier.BASIC);
    public static final DeferredBlock<PortBlock> ENERGY_PORT = ENERGY_PORTS.get(Tier.BASIC);
    public static final DeferredBlock<PipeBlock> GAS_PIPE = GAS_PIPES.get(Tier.BASIC);
    public static final DeferredBlock<PipeBlock> POWER_CABLE = POWER_CABLES.get(Tier.BASIC);

    static {
        renameTiers(BLOCKS);
    }

    /** Worlds from before the tiers were renamed keep their blocks and items. */
    static void renameTiers(DeferredRegister<?> register) {
        for (String name : List.of("item_port", "gas_port", "energy_port", "gas_pipe", "power_cable")) {
            register.addAlias(Biogenic.id("large_" + name), Biogenic.id("advanced_" + name));
            register.addAlias(Biogenic.id("huge_" + name), Biogenic.id("elite_" + name));
        }
    }

    /** The basic block keeps the plain name, the others get their tier in front. */
    private static <B extends Block> Map<Tier, DeferredBlock<B>> tiers(
            String name, BiFunction<Tier, BlockBehaviour.Properties, B> factory, BlockBehaviour.Properties properties) {
        Map<Tier, DeferredBlock<B>> blocks = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            String id = tier == Tier.BASIC ? name : tier.name().toLowerCase(Locale.ROOT) + "_" + name;
            blocks.put(tier, BLOCKS.registerBlock(id, blockProperties -> factory.apply(tier, blockProperties), properties));
        }
        return blocks;
    }

    /** All blocks of several size families, for block entity types and tests. */
    @SafeVarargs
    public static Block[] all(Map<Tier, ? extends DeferredBlock<?>>... families) {
        return Arrays.stream(families).flatMap(family -> family.values().stream()).map(DeferredBlock::get).toArray(Block[]::new);
    }

    private static BlockBehaviour.Properties machine() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.0F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops();
    }

    private ModBlocks() {
    }
}
