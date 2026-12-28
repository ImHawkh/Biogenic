package biogenic.test;

import biogenic.Biogenic;
import biogenic.Tier;
import biogenic.conveyor.BeltBlock;
import biogenic.conveyor.ScannerBlockEntity;
import biogenic.multiblock.ControllerBlock;
import biogenic.multiblock.DigesterBlockEntity;
import biogenic.multiblock.ItemPortBlock;
import biogenic.registry.ModBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Builds a sample plant in a fresh world, takes pictures and closes the game. Run with the "screenshots" run config. */
@EventBusSubscriber(modid = Biogenic.MOD_ID, value = Dist.CLIENT)
public final class ScreenshotTour {
    private static final boolean ENABLED = Boolean.getBoolean("biogenic.screenshots");
    private static final int Y = -60;
    private static final BlockPos DIGESTER = new BlockPos(0, Y, 0);
    private static final BlockPos PLANT = new BlockPos(8, Y, 0);
    private static final BlockPos BROKEN = new BlockPos(-6, Y, 0);
    private static final BlockPos CONTROLLER = DIGESTER.offset(2, 1, 0);
    private static boolean started;
    private static int ticks;
    private static double rideStart;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        game.mouseHandler.releaseMouse();
        if (!started && game.screen instanceof TitleScreen) {
            started = true;
            LevelSettings settings = new LevelSettings("Tour " + System.currentTimeMillis(), GameType.CREATIVE, false,
                    Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
            game.createWorldOpenFlows().createFreshLevel("tour" + System.currentTimeMillis(), settings,
                    new WorldOptions(1, false, false), registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), game.screen);
        }
        if (game.player == null || game.level == null || game.getSingleplayerServer() == null) {
            return;
        }
        if (ticks > 40 && ticks % 40 == 0) {
            com.mojang.logging.LogUtils.getLogger().info("tick {}: {} loops", ticks, biogenic.client.MachineSounds.playing());
        }
        if (ticks > 806 && game.level.getBlockState(SHREDDER).is(ModBlocks.SHREDDER) && !shredderLit
                && game.level.getBlockState(SHREDDER).getValue(biogenic.machine.MachineBlock.LIT)) {
            shredderLit = true;
            com.mojang.logging.LogUtils.getLogger().info("tick {}: shredder lit", ticks);
        }
        switch (++ticks) {
            case 40 -> onServer(game, ScreenshotTour::build);
            case 60 -> onServer(game, player -> look(player, new Vec3(6, Y + 4, -10), new Vec3(5, Y + 2, 1)));
            case 170 -> picture(game, "1_overview");
            case 172 -> onServer(game, player -> look(player, new Vec3(2.5, Y + 1, -3), CONTROLLER.getCenter()));
            case 200 -> picture(game, "2_digester");
            case 202 -> onServer(game, player -> look(player, new Vec3(9.5, Y + 1, -3), PLANT.offset(1, 1, 0).getCenter()));
            case 230 -> picture(game, "3_power_plant");
            case 232 -> onServer(game, player -> look(player, new Vec3(6.5, Y + 1, -3), new Vec3(6.5, Y + 1.5, 0.5)));
            case 262 -> picture(game, "4_gas_pipe");
            case 264 -> onServer(game, player -> look(player, new Vec3(14.5, Y + 1, -3), new Vec3(14.5, Y + 0.5, 0.5)));
            case 294 -> picture(game, "5_power_cable");
            case 296 -> onServer(game, player -> look(player, new Vec3(0.5, Y + 1, -3), DIGESTER.offset(0, 1, 0).getCenter()));
            case 326 -> picture(game, "6_item_port");
            case 328 -> onServer(game, player -> use(player, CONTROLLER));
            case 350 -> picture(game, "7_digester_menu");
            case 352 -> onServer(game, player -> look(player, new Vec3(9.5, Y + 1, -3), PLANT.offset(1, 1, 0).getCenter()));
            case 356 -> onServer(game, player -> use(player, PLANT.offset(1, 1, 0)));
            case 374 -> picture(game, "8_power_plant_menu");
            case 376 -> onServer(game, ServerPlayer::closeContainer);
            case 378 -> onServer(game, player -> look(player, new Vec3(-4.5, Y + 1, -3), BROKEN.offset(1, 1, 0).getCenter()));
            case 384 -> onServer(game, player -> use(player, BROKEN.offset(1, 1, 0)));
            case 401 -> picture(game, "9_missing_block");
            case 404 -> onServer(game, ScreenshotTour::showItems);
            case 412 -> game.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(game.player));
            case 430 -> picture(game, "10_items");
            case 440 -> game.setScreen(null);
            case 442 -> onServer(game, ScreenshotTour::buildBelts);
            case 444 -> onServer(game, player -> look(player, new Vec3(36.5, Y + 3, -3.5), new Vec3(36.3, Y, 2.5)));
            case 560 -> picture(game, "11_belts");
            case 562 -> onServer(game, player -> look(player, new Vec3(36.5, Y + 0.6, 0.3), new Vec3(35.5, Y + 0.3, 2.5)));
            case 600 -> picture(game, "12_scanner");
            case 602 -> onServer(game, player -> look(player, new Vec3(40, Y + 1, -0.8), new Vec3(40, Y + 0.8, 2.5)));
            case 640 -> picture(game, "13_slopes");
            case 642 -> onServer(game, player -> look(player, new Vec3(35.5, Y + 1, 0.5), SCANNER.getCenter()));
            case 646 -> onServer(game, player -> use(player, SCANNER));
            case 664 -> picture(game, "14_scanner_waste");
            case 666 -> onServer(game, player -> {
                ScannerBlockEntity scanner = (ScannerBlockEntity) player.serverLevel().getBlockEntity(SCANNER);
                scanner.setCustom(true);
                scanner.filters().setItem(0, new ItemStack(Items.IRON_INGOT));
                scanner.filters().setItem(1, new ItemStack(Items.GOLD_INGOT));
                scanner.filters().setItem(9, new ItemStack(Items.ROTTEN_FLESH));
                scanner.filters().setItem(10, new ItemStack(Items.WHEAT));
                scanner.filters().setItem(18, new ItemStack(Items.BONE));
            });
            case 684 -> picture(game, "15_scanner_custom");
            case 686 -> onServer(game, ServerPlayer::closeContainer);
            case 688 -> onServer(game, player -> look(player, new Vec3(30.5, Y + 1, 0), new Vec3(30.5, Y + 1.3, 2.5)));
            case 712 -> picture(game, "16_collector");
            case 714 -> onServer(game, player -> use(player, new BlockPos(30, Y + 1, 2)));
            case 732 -> picture(game, "17_collector_menu");
            case 734 -> onServer(game, player -> {
                player.closeContainer();
                FEEDER.set(null);
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                player.teleportTo(player.serverLevel(), 31.5, Y + 0.3, 2.5, -90, 30);
            });
            case 744 -> rideStart = game.player.getX();
            case 754 -> com.mojang.logging.LogUtils.getLogger().info("player ride: {} blocks in 10 ticks", game.player.getX() - rideStart);
            case 800 -> com.mojang.logging.LogUtils.getLogger().info("player ride: stopped at x {}", game.player.getX());
            case 802 -> picture(game, "18_player_at_scanner");
            case 806 -> onServer(game, player -> {
                buildMachines(player);
                buildIncinerator(player);
            });
            case 808 -> onServer(game, player -> look(player, new Vec3(53.5, Y + 1, -1.5), new Vec3(53.5, Y + 0.7, 2.5)));
            case 830 -> picture(game, "19_machines");
            case 832 -> onServer(game, player -> look(player, new Vec3(48.5, Y + 2.5, 0), new Vec3(52.5, Y + 0.5, 2.5)));
            case 848 -> picture(game, "25_machines_outputs");
            case 850 -> onServer(game, player -> look(player, new Vec3(53.5, Y + 1, -1.5), new Vec3(53.5, Y + 0.7, 2.5)));
            case 852 -> onServer(game, player -> use(player, SHREDDER));
            case 870 -> picture(game, "20_shredder_menu");
            case 872 -> TestJeiPlugin.show(0);
            case 878 -> picture(game, "21_jei_digesting");
            case 880 -> TestJeiPlugin.show(1);
            case 886 -> picture(game, "22_jei_shredding");
            case 888 -> TestJeiPlugin.show(2);
            case 894 -> picture(game, "23_jei_burning");
            case 896 -> TestJeiPlugin.show(3);
            case 902 -> picture(game, "26_jei_dismantling");
            case 904 -> TestJeiPlugin.show(4);
            case 912 -> picture(game, "27_jei_recycling");
            case 914 -> TestJeiPlugin.show(5);
            case 922 -> picture(game, "28_jei_incinerating");
            case 924 -> {
                game.setScreen(null);
                onServer(game, player -> {
                    player.closeContainer();
                    look(player, new Vec3(66, Y + 3, -6), new Vec3(63.5, Y + 2.5, 1));
                });
            }
            case 950 -> picture(game, "29_incinerator");
            case 952 -> onServer(game, player -> look(player, new Vec3(62.5, Y + 1, -3), INCINERATOR.offset(2, 1, 0).getCenter()));
            case 960 -> onServer(game, player -> use(player, INCINERATOR.offset(2, 1, 0)));
            case 978 -> picture(game, "30_incinerator_menu");
            case 980 -> onServer(game, player -> {
                player.closeContainer();
                look(player, new Vec3(68.5, Y + 0.5, -2.5), new Vec3(68.5, Y + 1, 1.5));
            });
            case 1010 -> picture(game, "31_carbon_dioxide_tank");
            case 1012 -> onServer(game, player -> {
                buildSides(player.serverLevel());
                look(player, new Vec3(52, Y + 3.2, -19), new Vec3(54, Y, -14));
            });
            case 1050 -> picture(game, "32_sides_found");
            case 1052 -> onServer(game, player -> look(player, new Vec3(51.5, Y + 2.2, 0), PRESS.getCenter()));
            case 1068 -> picture(game, "33_diamond_press");
            case 1070 -> onServer(game, player -> use(player, PRESS));
            case 1086 -> picture(game, "34_diamond_press_menu");
            case 1088 -> TestJeiPlugin.show(6);
            case 1096 -> picture(game, "35_jei_pressing");
            case 1098 -> {
                game.setScreen(null);
                onServer(game, player -> {
                    player.closeContainer();
                    look(player, new Vec3(51.5, Y + 3.2, 0), CHAMBER.getCenter());
                });
            }
            case 1114 -> picture(game, "36_growth_chamber");
            case 1116 -> onServer(game, player -> use(player, CHAMBER));
            case 1132 -> picture(game, "37_growth_chamber_menu");
            case 1134 -> TestJeiPlugin.show(7);
            case 1142 -> picture(game, "38_jei_growing");
            case 1144 -> TestJeiPlugin.show(5);
            case 1152 -> picture(game, "39_jei_incinerating");
            case 1156 -> {
                game.setScreen(null);
                onServer(game, player -> {
                    player.closeContainer();
                    player.serverLevel().removeBlock(SHREDDER, false);
                    player.getServer().getCommands().performPrefixedCommand(player.getServer().createCommandSourceStack(),
                            "advancement grant @a from biogenic:root");
                });
            }
            case 1166 -> {
                var advancements = game.player.connection.getAdvancements();
                game.setScreen(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(advancements));
                advancements.setSelectedTab(advancements.get(Biogenic.id("root")), true);
            }
            case 1182 -> picture(game, "24_advancements");
            case 1186 -> game.stop();
            default -> {
            }
        }
    }

    private static boolean shredderLit;

    @SubscribeEvent
    static void logSound(net.neoforged.neoforge.client.event.sound.PlaySoundEvent event) {
        if (event.getOriginalSound().getLocation().getNamespace().equals(Biogenic.MOD_ID)) {
            com.mojang.logging.LogUtils.getLogger().info("tick {}: sound {}", ticks, event.getName());
        }
    }

    private static void onServer(Minecraft game, java.util.function.Consumer<ServerPlayer> action) {
        var server = game.getSingleplayerServer();
        server.execute(() -> action.accept(server.getPlayerList().getPlayers().getFirst()));
    }

    private static void picture(Minecraft game, String name) {
        Screenshot.grab(game.gameDirectory, name + ".png", game.getMainRenderTarget(), message -> { });
    }

    private static void look(ServerPlayer player, Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from.add(0, player.getEyeHeight(), 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(player.serverLevel(), from.x, from.y, from.z, yaw, pitch);
    }

    private static void use(ServerPlayer player, BlockPos pos) {
        player.serverLevel().getBlockState(pos).useWithoutItem(player.serverLevel(), player,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    static void set(ServerLevel level, BlockPos pos, Block block) {
        set(level, pos, block.defaultBlockState());
    }

    static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    static void digester(ServerLevel level, BlockPos corner, int width, int height, int controller, Tier tier) {
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(width - 1, height - 1, width - 1))) {
            int x = pos.getX() - corner.getX();
            int y = pos.getY() - corner.getY();
            int z = pos.getZ() - corner.getZ();
            boolean edgeX = x == 0 || x == width - 1;
            boolean edgeZ = z == 0 || z == width - 1;
            boolean middle = y > 0 && y < height - 1;
            if (middle && !edgeX && !edgeZ) {
                continue;
            }
            set(level, pos, middle && edgeX != edgeZ ? ModBlocks.PLANT_GLASS.get() : ModBlocks.PLANT_CASING.get());
        }
        set(level, corner.offset(0, 1, 0), ModBlocks.ITEM_PORTS.get(tier).get());
        set(level, corner.offset(0, 0, 0), ModBlocks.ITEM_PORTS.get(tier).get().defaultBlockState().setValue(ItemPortBlock.OUTPUT, true));
        set(level, corner.offset(width - 1, 1, 0), ModBlocks.GAS_PORTS.get(tier).get());
        set(level, corner.offset(controller, 1, 0), ModBlocks.DIGESTER_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
    }

    static void build(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.setDayTime(5000);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        digester(level, DIGESTER, 5, 6, 2, Tier.ADVANCED);
        for (BlockPos pos : BlockPos.betweenClosed(PLANT, PLANT.offset(4, 2, 2))) {
            set(level, pos, ModBlocks.PLANT_CASING.get());
        }
        set(level, PLANT.offset(0, 1, 0), ModBlocks.GAS_PORTS.get(Tier.ADVANCED).get());
        set(level, PLANT.offset(4, 0, 0), ModBlocks.ENERGY_PORTS.get(Tier.ADVANCED).get());
        for (int x = 0; x < 5; x++) {
            set(level, PLANT.offset(x, 2, 0), ModBlocks.FLYWHEEL.get());
        }
        set(level, PLANT.offset(1, 1, 0), ModBlocks.POWER_PLANT_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
        set(level, new BlockPos(5, Y + 1, 0), ModBlocks.GAS_PIPES.get(Tier.ELITE).get());
        set(level, new BlockPos(6, Y + 1, 0), ModBlocks.GAS_PIPES.get(Tier.ADVANCED).get());
        set(level, new BlockPos(7, Y + 1, 0), ModBlocks.GAS_PIPES.get(Tier.ADVANCED).get());
        set(level, new BlockPos(13, Y, 0), ModBlocks.POWER_CABLES.get(Tier.ELITE).get());
        set(level, new BlockPos(14, Y, 0), ModBlocks.POWER_CABLES.get(Tier.ADVANCED).get());
        set(level, new BlockPos(15, Y, 0), ModBlocks.POWER_CABLES.get(Tier.ADVANCED).get());
        set(level, new BlockPos(16, Y, 0), Blocks.TARGET);
        digester(level, BROKEN, 3, 4, 1, Tier.BASIC);
        set(level, BROKEN.offset(2, 2, 0), Blocks.AIR);
        player.getInventory().clearContent();
        FILL.set(level);
    }

    private static final java.util.concurrent.atomic.AtomicReference<ServerLevel> FILL = new java.util.concurrent.atomic.AtomicReference<>();

    /** Slots only open after the controller has checked the structure, so the trash comes a little later. */
    @SubscribeEvent
    static void fill(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        ServerLevel level = FILL.get();
        if (level != null && level.getBlockEntity(CONTROLLER) instanceof DigesterBlockEntity digester && digester.isFormed()) {
            FILL.set(null);
            for (int i = 0; i < 8; i++) {
                ItemHandlerHelper.insertItemStacked(digester.trash(), new ItemStack(Items.ROTTEN_FLESH, 64), false);
                ItemHandlerHelper.insertItemStacked(digester.trash(), new ItemStack(Items.WHEAT, 64), false);
                ItemHandlerHelper.insertItemStacked(digester.trash(), new ItemStack(Items.OAK_LEAVES, 40), false);
            }
            digester.toggleDestroyGas();
        }
    }

    private static final BlockPos SCANNER = new BlockPos(35, Y, 2);

    private static void belt(ServerLevel level, int x, int y, int z, Direction direction) {
        set(level, new BlockPos(x, Y + y, z), ModBlocks.CONVEYOR_BELT.get().defaultBlockState().setValue(BeltBlock.FACING, direction));
    }

    /** Collector on a belt, scanner with an extra chest, slope over a wall, curve into a digester. */
    static void buildBelts(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setGameMode(GameType.CREATIVE);
        for (int x = 30; x < 38; x++) {
            belt(level, x, 0, 2, Direction.EAST);
        }
        set(level, new BlockPos(30, Y + 1, 2), ModBlocks.WASTE_COLLECTOR.get());
        set(level, SCANNER, ModBlocks.WASTE_SCANNER.get().defaultBlockState().setValue(BeltBlock.FACING, Direction.EAST));
        belt(level, 35, 0, 3, Direction.SOUTH);
        set(level, new BlockPos(35, Y, 4), Blocks.CHEST);
        belt(level, 38, 0, 2, Direction.EAST);
        set(level, new BlockPos(39, Y, 2), Blocks.STONE_BRICKS);
        belt(level, 39, 1, 2, Direction.EAST);
        belt(level, 40, 0, 2, Direction.EAST);
        belt(level, 41, 0, 2, Direction.EAST);
        belt(level, 42, 0, 2, Direction.SOUTH);
        belt(level, 42, 0, 3, Direction.SOUTH);
        belt(level, 42, 0, 4, Direction.SOUTH);
        set(level, new BlockPos(42, Y, 5), Blocks.CHEST);
        FEEDER.set(level);
    }

    private static final java.util.concurrent.atomic.AtomicReference<ServerLevel> FEEDER = new java.util.concurrent.atomic.AtomicReference<>();

    /** Drops what a monster farm would. */
    @SubscribeEvent
    static void drop(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        ServerLevel level = FEEDER.get();
        if (level != null && level.getGameTime() % 12 == 0) {
            var drops = new net.minecraft.world.item.Item[] {Items.ROTTEN_FLESH, Items.IRON_INGOT, Items.PUMPKIN, Items.WHEAT, Items.IRON_HELMET};
            ItemStack stack = new ItemStack(drops[(int) (level.getGameTime() / 12 % drops.length)]);
            level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, 30.5, Y + 1, 4.5, stack, 0, 0, 0));
        }
    }

    private static final BlockPos SHREDDER = new BlockPos(51, Y, 2);

    /** Shredder, then tanks and batteries, some of them filled. */
    static void buildMachines(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        set(level, SHREDDER, ModBlocks.SHREDDER.get());
        var shredder = (biogenic.machine.ShredderBlockEntity) level.getBlockEntity(SHREDDER);
        shredder.energy().receiveEnergy(400_000, false);
        for (int slot = 0; slot < 3; slot++) {
            shredder.items().setStackInSlot(slot, new ItemStack(slot == 0 ? Items.HAY_BLOCK : slot == 1 ? Items.ROTTEN_FLESH : Items.OAK_LEAVES, 40));
        }
        // Faster ones stand on top.
        for (int i = 1; i < 3; i++) {
            set(level, SHREDDER.offset(i, 1, 0), ModBlocks.SHREDDER.get().defaultBlockState()
                    .setValue(biogenic.machine.MachineBlock.TIER, biogenic.Tier.values()[i]));
        }
        for (int i = 0; i < 2; i++) {
            BlockPos pos = SHREDDER.offset(3 + i, 1, 0);
            set(level, pos, i == 0 ? ModBlocks.DISMANTLER.get() : ModBlocks.METAL_RECYCLER.get());
            var machine = (biogenic.machine.MachineBlockEntity) level.getBlockEntity(pos);
            machine.energy().receiveEnergy(400_000, false);
            machine.items().setStackInSlot(0, new ItemStack(i == 0 ? Items.IRON_BARS : biogenic.registry.ModItems.SCRAPS.get(biogenic.machine.Metal.IRON).get(), 64));
        }
        set(level, PRESS, ModBlocks.DIAMOND_PRESS.get());
        var press = (biogenic.machine.DiamondPressBlockEntity) level.getBlockEntity(PRESS);
        press.energy().receiveEnergy(400_000, false);
        press.items().setStackInSlot(0, new ItemStack(Items.COAL, 40));
        press.gasInput().fill(new net.neoforged.neoforge.fluids.FluidStack(biogenic.registry.ModFluids.CARBON_DIOXIDE.get(), 45_000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        set(level, CHAMBER, ModBlocks.GROWTH_CHAMBER.get());
        var chamber = (biogenic.machine.GrowthChamberBlockEntity) level.getBlockEntity(CHAMBER);
        chamber.energy().receiveEnergy(400_000, false);
        chamber.items().setStackInSlot(0, new ItemStack(biogenic.registry.ModItems.ROUGH_DIAMOND.get(), 5));
        chamber.gasInput().fill(new net.neoforged.neoforge.fluids.FluidStack(biogenic.registry.ModFluids.BIOGAS.get(), 15_000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        for (int i = 0; i < 4; i++) {
            Block block = i < 2 ? ModBlocks.GAS_TANK.get() : ModBlocks.BATTERY.get();
            BlockPos pos = new BlockPos(52 + i, Y, 2);
            set(level, pos, block.defaultBlockState().setValue(biogenic.storage.StorageBlock.FACING, i % 2 == 0 ? Direction.NORTH : Direction.SOUTH));
            ((biogenic.storage.StorageBlockEntity) level.getBlockEntity(pos)).insert(i < 2 ? 400_000 : 12_400_000, false);
        }
    }

    private static final BlockPos PRESS = SHREDDER.above();
    private static final BlockPos CHAMBER = PRESS.above();

    /** The front starts at the cable, the machine has to find the belt on its own. */
    static void buildSides(ServerLevel level) {
        BlockPos machine = new BlockPos(53, Y, -14);
        set(level, machine, ModBlocks.SHREDDER.get().defaultBlockState().setValue(biogenic.machine.MachineBlock.FACING, Direction.EAST));
        for (int i = 1; i < 4; i++) {
            set(level, machine.west(i), ModBlocks.CONVEYOR_BELT.get().defaultBlockState().setValue(biogenic.conveyor.BeltBlock.FACING, Direction.EAST));
            set(level, machine.north(i), ModBlocks.CONVEYOR_BELT.get().defaultBlockState().setValue(biogenic.conveyor.BeltBlock.FACING, Direction.NORTH));
            set(level, machine.east(i), i < 3 ? ModBlocks.POWER_CABLE.get().defaultBlockState()
                    : ModBlocks.BATTERY.get().defaultBlockState().setValue(biogenic.storage.StorageBlock.FACING, Direction.WEST));
        }
        ((biogenic.storage.StorageBlockEntity) level.getBlockEntity(machine.east(3))).insert(5_000_000, false);
        ((biogenic.machine.MachineBlockEntity) level.getBlockEntity(machine)).items().setStackInSlot(0, new ItemStack(Items.ROTTEN_FLESH, 20));
    }

    private static final BlockPos INCINERATOR = new BlockPos(60, Y, 0);

    /** Incinerator with a tank for the carbon dioxide and a battery. */
    static void buildIncinerator(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        digester(level, INCINERATOR, 5, 6, 2, Tier.BASIC);
        set(level, INCINERATOR, ModBlocks.ENERGY_PORT.get());
        set(level, INCINERATOR.offset(2, 1, 0), ModBlocks.INCINERATOR_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
        BlockPos battery = INCINERATOR.west();
        set(level, battery, ModBlocks.BATTERY.get().defaultBlockState().setValue(biogenic.storage.StorageBlock.FACING, Direction.EAST));
        ((biogenic.storage.StorageBlockEntity) level.getBlockEntity(battery)).insert(10_000_000, false);
        for (int x = 65; x < 68; x++) {
            set(level, new BlockPos(x, Y + 1, 0), ModBlocks.GAS_PIPE.get());
        }
        BlockPos tank = new BlockPos(68, Y + 1, 0);
        set(level, tank, ModBlocks.GAS_TANK.get().defaultBlockState().setValue(biogenic.storage.StorageBlock.FACING, Direction.EAST));
        ((biogenic.storage.GasTankBlockEntity) level.getBlockEntity(tank)).handler(Direction.WEST).fill(
                new net.neoforged.neoforge.fluids.FluidStack(biogenic.registry.ModFluids.CARBON_DIOXIDE.get(), 400_000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        INCINERATOR_FILL.set(level);
    }

    private static final java.util.concurrent.atomic.AtomicReference<ServerLevel> INCINERATOR_FILL = new java.util.concurrent.atomic.AtomicReference<>();

    @SubscribeEvent
    static void fuel(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        ServerLevel level = INCINERATOR_FILL.get();
        if (level != null && level.getBlockEntity(INCINERATOR.offset(2, 1, 0)) instanceof biogenic.multiblock.IncineratorBlockEntity plant && plant.isFormed()) {
            INCINERATOR_FILL.set(null);
            for (int i = 0; i < 14; i++) {
                ItemHandlerHelper.insertItemStacked(plant.trash(), new ItemStack(i % 3 == 0 ? Items.OAK_LOG : i % 3 == 1 ? Items.WHITE_WOOL : Items.OAK_PLANKS, 64), false);
            }
        }
    }

    private static void showItems(ServerPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        for (var entry : biogenic.registry.ModItems.ITEMS.getEntries()) {
            player.getInventory().add(new ItemStack(entry.get()));
        }
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(biogenic.registry.ModItems.WRENCH.get()));
    }

    private ScreenshotTour() {
    }
}
