package biogenic.registry;

import biogenic.Biogenic;
import biogenic.Transport;
import biogenic.conveyor.CollectorBlockEntity;
import biogenic.conveyor.ConveyorBlockEntity;
import biogenic.conveyor.ScannerBlockEntity;
import biogenic.multiblock.DigesterBlockEntity;
import biogenic.multiblock.FlywheelBlockEntity;
import biogenic.multiblock.IncineratorBlockEntity;
import biogenic.multiblock.PortBlockEntity;
import biogenic.multiblock.PowerPlantBlockEntity;
import biogenic.network.PipeBlockEntity;
import biogenic.machine.DiamondPressBlockEntity;
import biogenic.machine.GrowthChamberBlockEntity;
import biogenic.machine.MachineBlockEntity;
import biogenic.machine.MetalBlockEntity;
import biogenic.machine.ShredderBlockEntity;
import biogenic.storage.BatteryBlockEntity;
import biogenic.storage.GasTankBlockEntity;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Biogenic.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DigesterBlockEntity>> DIGESTER =
            BLOCK_ENTITIES.register("digester", () -> BlockEntityType.Builder
                    .of(DigesterBlockEntity::new, ModBlocks.DIGESTER_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PowerPlantBlockEntity>> POWER_PLANT =
            BLOCK_ENTITIES.register("power_plant", () -> BlockEntityType.Builder
                    .of(PowerPlantBlockEntity::new, ModBlocks.POWER_PLANT_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<IncineratorBlockEntity>> INCINERATOR =
            BLOCK_ENTITIES.register("incinerator", () -> BlockEntityType.Builder
                    .of(IncineratorBlockEntity::new, ModBlocks.INCINERATOR_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FlywheelBlockEntity>> FLYWHEEL =
            BLOCK_ENTITIES.register("flywheel", () -> BlockEntityType.Builder
                    .of(FlywheelBlockEntity::new, ModBlocks.FLYWHEEL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PortBlockEntity>> PORT =
            BLOCK_ENTITIES.register("port", () -> BlockEntityType.Builder
                    .of(PortBlockEntity::new, ModBlocks.all(ModBlocks.ITEM_PORTS, ModBlocks.GAS_PORTS,
                            ModBlocks.ENERGY_PORTS)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipeBlockEntity>> PIPE =
            BLOCK_ENTITIES.register("pipe", () -> BlockEntityType.Builder
                    .of(PipeBlockEntity::new, ModBlocks.all(ModBlocks.GAS_PIPES, ModBlocks.POWER_CABLES)).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConveyorBlockEntity>> CONVEYOR =
            BLOCK_ENTITIES.register("conveyor", () -> BlockEntityType.Builder
                    .of(ConveyorBlockEntity::new, ModBlocks.CONVEYOR_BELT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ScannerBlockEntity>> SCANNER =
            BLOCK_ENTITIES.register("scanner", () -> BlockEntityType.Builder
                    .of(ScannerBlockEntity::new, ModBlocks.WASTE_SCANNER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CollectorBlockEntity>> COLLECTOR =
            BLOCK_ENTITIES.register("collector", () -> BlockEntityType.Builder
                    .of(CollectorBlockEntity::new, ModBlocks.WASTE_COLLECTOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShredderBlockEntity>> SHREDDER =
            BLOCK_ENTITIES.register("shredder", () -> BlockEntityType.Builder
                    .of(ShredderBlockEntity::new, ModBlocks.SHREDDER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MetalBlockEntity>> DISMANTLER =
            BLOCK_ENTITIES.register("dismantler", () -> BlockEntityType.Builder
                    .of(MetalBlockEntity::dismantler, ModBlocks.DISMANTLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MetalBlockEntity>> METAL_RECYCLER =
            BLOCK_ENTITIES.register("metal_recycler", () -> BlockEntityType.Builder
                    .of(MetalBlockEntity::recycler, ModBlocks.METAL_RECYCLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DiamondPressBlockEntity>> DIAMOND_PRESS =
            BLOCK_ENTITIES.register("diamond_press", () -> BlockEntityType.Builder
                    .of(DiamondPressBlockEntity::new, ModBlocks.DIAMOND_PRESS.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GrowthChamberBlockEntity>> GROWTH_CHAMBER =
            BLOCK_ENTITIES.register("growth_chamber", () -> BlockEntityType.Builder
                    .of(GrowthChamberBlockEntity::new, ModBlocks.GROWTH_CHAMBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasTankBlockEntity>> GAS_TANK =
            BLOCK_ENTITIES.register("gas_tank", () -> BlockEntityType.Builder
                    .of(GasTankBlockEntity::new, ModBlocks.GAS_TANK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatteryBlockEntity>> BATTERY =
            BLOCK_ENTITIES.register("battery", () -> BlockEntityType.Builder
                    .of(BatteryBlockEntity::new, ModBlocks.BATTERY.get()).build(null));

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (var machine : List.of(SHREDDER, DISMANTLER, METAL_RECYCLER, DIAMOND_PRESS, GROWTH_CHAMBER)) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, machine.get(), (blockEntity, side) -> ((MachineBlockEntity) blockEntity).access());
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, machine.get(), (blockEntity, side) -> ((MachineBlockEntity) blockEntity).energy());
        }
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, DIAMOND_PRESS.get(), (press, side) -> press.gasInput());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, GROWTH_CHAMBER.get(), (chamber, side) -> chamber.gasInput());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, GAS_TANK.get(), GasTankBlockEntity::handler);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BATTERY.get(), BatteryBlockEntity::handler);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CONVEYOR.get(), ConveyorBlockEntity::input);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SCANNER.get(), ConveyorBlockEntity::input);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PORT.get(),
                (port, side) -> port.transport() == Transport.ITEMS ? port.itemHandler() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PORT.get(),
                (port, side) -> port.transport() == Transport.GAS ? port.gasHandler() : null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PORT.get(),
                (port, side) -> port.transport() == Transport.ENERGY ? port.energyHandler() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PIPE.get(),
                (pipe, side) -> pipe.transport() == Transport.GAS ? pipe.gasHandler(side) : null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PIPE.get(),
                (pipe, side) -> pipe.transport() == Transport.ENERGY ? pipe.energyHandler(side) : null);
    }

    private ModBlockEntities() {
    }
}
