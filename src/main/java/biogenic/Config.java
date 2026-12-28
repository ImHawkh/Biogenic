package biogenic;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Balance values. Stored per world and synced to clients. */
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue BATCH_GAS = BUILDER
            .comment("Biogas in mB that one batch of trash has to give at least. Each batch makes one compost.")
            .defineInRange("digester.batchGas", 8000, 1, 1_000_000);
    public static final ModConfigSpec.IntValue BATCH_TICKS = BUILDER
            .comment("Ticks that a digester needs for a batch. 20 ticks are one second.")
            .defineInRange("digester.batchTicks", 160, 1, 72_000);
    public static final ModConfigSpec.IntValue BLOCKS_PER_BATCH = BUILDER
            .comment("A digester works on one batch at a time for each group of this many hollow blocks.")
            .defineInRange("digester.blocksPerBatch", 20, 1, 1000);
    public static final ModConfigSpec.IntValue ENERGY_PER_GAS = BUILDER
            .comment("Energy in FE that the power plant gets out of 1 mB biogas.")
            .defineInRange("powerPlant.energyPerGas", 100, 1, 10_000);
    public static final ModConfigSpec.IntValue BURN_RATE = BUILDER
            .comment("Biogas in mB per tick that each flywheel burns at most. Every block of depth beyond two adds the same again.")
            .defineInRange("powerPlant.burnRatePerFlywheel", 10, 1, 1000);
    public static final ModConfigSpec.IntValue INCINERATOR_ENERGY = BUILDER
            .comment("Energy in FE per tick that the incinerator makes for each group of 20 hollow blocks.")
            .defineInRange("incinerator.energyPerTick", 1000, 1, 1_000_000);
    public static final ModConfigSpec.IntValue ENERGY_PER_CARBON_DIOXIDE = BUILDER
            .comment("Energy in FE that the incinerator makes along with 1 mB carbon dioxide.")
            .defineInRange("incinerator.energyPerCarbonDioxide", 20, 1, 1_000_000);
    public static final ModConfigSpec.IntValue GAS_THROUGHPUT = BUILDER
            .comment("Gas in mB per tick through basic gas pipes and ports. Advanced ones move 4 times, elite ones 16 times as much.")
            .defineInRange("transport.gasPerTick", 250, 1, 1_000_000);
    public static final ModConfigSpec.IntValue ENERGY_THROUGHPUT = BUILDER
            .comment("Energy in FE per tick through basic cables and ports. Advanced ones move 4 times, elite ones 16 times as much.")
            .defineInRange("transport.energyPerTick", 20_000, 1, 100_000_000);
    public static final ModConfigSpec.IntValue ITEM_THROUGHPUT = BUILDER
            .comment("Items per second through basic item ports. Advanced ones move 4 times, elite ones 16 times as much.")
            .defineInRange("transport.itemsPerSecond", 10, 1, 1_000_000);

    public static final ModConfigSpec.IntValue BELT_STACK = BUILDER
            .comment("Most items that lie together in one place on a conveyor belt. A belt moves about five places per second.")
            .defineInRange("conveyor.itemsPerPlace", 16, 1, 64);
    public static final ModConfigSpec.IntValue COLLECTOR_RANGE = BUILDER
            .comment("Largest range in blocks that players can choose for a waste collector.")
            .defineInRange("collector.maxRange", 8, 1, 32);

    public static final ModConfigSpec.IntValue SHREDDER_GAS_PERCENT = BUILDER
            .comment("Biogas that trash gives after shredding, in percent of what it gives without.")
            .defineInRange("shredder.gasPercent", 210, 1, 1000);
    public static final ModConfigSpec.IntValue SHREDDER_ENERGY = BUILDER
            .comment("Energy in FE for each shredded waste.")
            .defineInRange("shredder.energyPerItem", 20_000, 0, 10_000_000);
    public static final ModConfigSpec.IntValue SHREDDER_TICKS = BUILDER
            .comment("Ticks for each shredded waste.")
            .defineInRange("shredder.ticksPerItem", 40, 1, 1200);

    public static final ModConfigSpec.IntValue RECYCLER_PERCENT = BUILDER
            .comment("Metal that the recycler gets out of a whole item, in percent. The dismantler gets everything.")
            .defineInRange("metal.recyclerPercent", 75, 1, 100);
    public static final ModConfigSpec.IntValue METAL_ENERGY = BUILDER
            .comment("Energy in FE for each item in the dismantler or recycler. Scrap needs a quarter.")
            .defineInRange("metal.energyPerItem", 20_000, 0, 10_000_000);
    public static final ModConfigSpec.IntValue METAL_TICKS = BUILDER
            .comment("Ticks for each item in the dismantler or recycler. Scrap needs a quarter.")
            .defineInRange("metal.ticksPerItem", 40, 1, 1200);

    public static final ModConfigSpec.IntValue PRESS_COAL = BUILDER
            .comment("Coal that the diamond press needs for each diamond.")
            .defineInRange("diamondPress.coalPerDiamond", 4, 1, 64);
    public static final ModConfigSpec.IntValue PRESS_CARBON_DIOXIDE = BUILDER
            .comment("Carbon dioxide in mB for each diamond.")
            .defineInRange("diamondPress.carbonDioxidePerDiamond", 64_000, 1, 100_000_000);
    public static final ModConfigSpec.IntValue PRESS_ENERGY = BUILDER
            .comment("Energy in FE for each diamond.")
            .defineInRange("diamondPress.energyPerDiamond", 2_000_000, 0, 100_000_000);
    public static final ModConfigSpec.IntValue PRESS_TICKS = BUILDER
            .comment("Ticks for each diamond.")
            .defineInRange("diamondPress.ticksPerDiamond", 1200, 1, 72_000);

    public static final ModConfigSpec.IntValue TANK_CAPACITY = BUILDER
            .comment("Gas in mB that a gas tank holds.")
            .defineInRange("gasTank.capacity", 640_000, 1000, 1_000_000_000);
    public static final ModConfigSpec.IntValue BATTERY_CAPACITY = BUILDER
            .comment("Energy in FE that a battery holds.")
            .defineInRange("battery.capacity", 20_000_000, 1000, 1_000_000_000);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
