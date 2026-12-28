package biogenic.test;

import biogenic.Biogenic;
import biogenic.Tier;
import biogenic.conveyor.BeltBlock;
import biogenic.conveyor.BeltItem;
import biogenic.conveyor.ConveyorBlockEntity;
import biogenic.machine.MachineBlock;
import biogenic.machine.MachineBlockEntity;
import biogenic.menu.HollowPlantMenu;
import biogenic.multiblock.DigesterBlockEntity;
import biogenic.multiblock.HollowPlantBlockEntity;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.storage.GasTankBlockEntity;
import biogenic.storage.StorageBlock;
import biogenic.storage.StorageBlockEntity;
import com.mojang.logging.LogUtils;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Two real clients in one world. The host opens the world and tells the guest what to do through a file. The connection
 * only listens on this computer. Run with the "hardeningHost" and "hardeningGuest" run configs.
 */
@EventBusSubscriber(modid = Biogenic.MOD_ID, value = Dist.CLIENT)
public final class HardeningTour {
    private static final String ROLE = System.getProperty("biogenic.hardening", "");
    private static final Path DIR = Path.of(System.getProperty("biogenic.hardeningDir", "."));
    private static final int PORT = 25599;
    private static final int Y = -60;
    private static final BlockPos SHREDDER = new BlockPos(0, Y, -30);
    private static final BlockPos DIGESTER = new BlockPos(5, Y, -36);
    private static final BlockPos CONTROLLER = DIGESTER.offset(2, 1, 0);
    private static final BlockPos SCANNER = new BlockPos(-4, Y, -30);
    private static final AABB FUZZ_AREA = new AABB(-20, Y - 2, -50, 25, Y + 12, -20);
    private static final Random RANDOM = new Random(42);

    private static boolean started;
    private static volatile boolean fuzzing;
    private static int clicks;
    private static int failed;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (ROLE.isEmpty()) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        game.mouseHandler.releaseMouse();
        game.options.pauseOnLostFocus = false;
        if (!started && game.screen instanceof TitleScreen) {
            started = true;
            Thread script = new Thread(() -> {
                try {
                    if (ROLE.equals("Host")) {
                        host(game);
                    } else {
                        guest(game);
                    }
                } catch (Throwable problem) {
                    LogUtils.getLogger().error("HARDENING FAIL script", problem);
                    write("command", "quit");
                }
                game.execute(game::stop);
            }, "hardening");
            script.setDaemon(true);
            script.start();
        }
        if (fuzzing && game.player != null) {
            fuzz(game);
        }
    }

    // --- Helpers ---

    private static void write(String name, String text) {
        try {
            Path temporary = DIR.resolve(name + ".tmp");
            Files.writeString(temporary, text);
            Files.move(temporary, DIR.resolve(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException problem) {
            throw new java.io.UncheckedIOException(problem);
        }
    }

    private static String read(String name) {
        try {
            return Files.exists(DIR.resolve(name)) ? Files.readString(DIR.resolve(name)) : "";
        } catch (java.io.IOException problem) {
            return "";
        }
    }

    private static void sleep(int milliseconds) throws InterruptedException {
        Thread.sleep(milliseconds);
    }

    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 600; i++) {
            if (condition.getAsBoolean()) {
                return;
            }
            sleep(50);
        }
        throw new IllegalStateException("waited too long for: " + what);
    }

    private static <T> T server(Minecraft game, Callable<T> action) throws Exception {
        return game.getSingleplayerServer().submit(() -> {
            try {
                return action.call();
            } catch (Exception problem) {
                throw new IllegalStateException(problem);
            }
        }).get();
    }

    private static void check(String name, boolean fine, String detail) {
        if (!fine) {
            failed++;
        }
        LogUtils.getLogger().info("HARDENING {} {}: {}", fine ? "ok  " : "FAIL", name, detail);
    }

    // --- Guest ---

    private static void guest(Minecraft game) throws Exception {
        String last = "";
        while (true) {
            String command = read("command");
            if (!command.equals(last)) {
                last = command;
                String[] words = command.split(" ");
                switch (words[0]) {
                    case "join" -> game.execute(() -> ConnectScreen.startConnecting(new TitleScreen(), game,
                            ServerAddress.parseString("127.0.0.1:" + PORT),
                            new ServerData("Hardening", "127.0.0.1:" + PORT, ServerData.Type.OTHER), false, null));
                    case "leave" -> game.execute(() -> leave(game));
                    case "fuzz" -> fuzzing = true;
                    case "calm" -> fuzzing = false;
                    case "look" -> write(words[1], game.submit(() -> describe(game.level)).get());
                    case "quit" -> {
                        return;
                    }
                    default -> {
                    }
                }
            }
            sleep(50);
        }
    }

    private static void leave(Minecraft game) {
        boolean local = game.isLocalServer();
        if (game.level != null) {
            game.level.disconnect();
        }
        if (local) {
            game.disconnect(new GenericMessageScreen(Component.literal("Saving")));
        } else {
            game.disconnect();
        }
        game.setScreen(new TitleScreen());
    }

    /** What a client knows about all blocks of the mod around the sample plants. */
    private static String describe(Level level) {
        StringBuilder text = new StringBuilder();
        for (BlockPos pos : BlockPos.betweenClosed(-8, Y, -16, 70, Y + 7, 8)) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getBlock().getDescriptionId().contains(Biogenic.MOD_ID)) {
                continue;
            }
            text.append(pos.toShortString()).append(' ').append(state);
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof ConveyorBlockEntity belt) {
                for (BeltItem item : belt.items()) {
                    text.append(' ').append(item.stack());
                }
            }
            if (level.isClientSide && blockEntity instanceof HollowPlantBlockEntity plant) {
                text.append(" height ").append(plant.shownHeight()).append(" of ").append(plant.shownSize().toShortString());
            }
            text.append('\n');
        }
        return text.toString();
    }

    // --- Clicking around ---

    /** Clicks like a player who has gone wild. Never throws anything out of the window. */
    private static void fuzz(Minecraft game) {
        AbstractContainerMenu menu = game.player.containerMenu;
        if (menu == game.player.inventoryMenu) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            clicks++;
            int slot = RANDOM.nextInt(menu.slots.size());
            switch (RANDOM.nextInt(8)) {
                case 0, 1, 2 -> click(game, menu, slot, RANDOM.nextInt(2), ClickType.PICKUP);
                case 3, 4 -> click(game, menu, slot, 0, ClickType.QUICK_MOVE);
                case 5 -> click(game, menu, slot, RANDOM.nextInt(9), ClickType.SWAP);
                case 6 -> click(game, menu, slot, 0, ClickType.PICKUP_ALL);
                default -> {
                    int kind = RANDOM.nextInt(2);
                    click(game, menu, -999, AbstractContainerMenu.getQuickcraftMask(0, kind), ClickType.QUICK_CRAFT);
                    for (int j = 0; j < 4; j++) {
                        click(game, menu, RANDOM.nextInt(menu.slots.size()), AbstractContainerMenu.getQuickcraftMask(1, kind), ClickType.QUICK_CRAFT);
                    }
                    click(game, menu, -999, AbstractContainerMenu.getQuickcraftMask(2, kind), ClickType.QUICK_CRAFT);
                }
            }
        }
        if (menu instanceof HollowPlantMenu plant && plant.lastRow() > 0 && RANDOM.nextInt(4) == 0) {
            game.gameMode.handleInventoryButtonClick(menu.containerId, HollowPlantMenu.BUTTON_SCROLL + RANDOM.nextInt(plant.lastRow() + 1));
        }
    }

    private static void click(Minecraft game, AbstractContainerMenu menu, int slot, int button, ClickType type) {
        game.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, game.player);
    }

    /** All items in the test area, no matter where. */
    private static Map<String, Integer> everything(ServerLevel level) {
        Map<String, Integer> items = new TreeMap<>();
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                add(items, player.getInventory().getItem(slot));
            }
            add(items, player.containerMenu.getCarried());
        }
        if (level.getBlockEntity(SHREDDER) instanceof MachineBlockEntity machine) {
            add(items, machine.items());
        }
        if (level.getBlockEntity(CONTROLLER) instanceof DigesterBlockEntity digester) {
            add(items, digester.trash());
        }
        level.getEntitiesOfClass(ItemEntity.class, FUZZ_AREA).forEach(entity -> add(items, entity.getItem()));
        items.keySet().removeIf(name -> name.contains(Biogenic.MOD_ID));
        return items;
    }

    private static void add(Map<String, Integer> items, ItemStack stack) {
        if (!stack.isEmpty()) {
            items.merge(stack.getItem().toString(), stack.getCount(), Integer::sum);
        }
    }

    private static void add(Map<String, Integer> items, IItemHandler handler) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            add(items, handler.getStackInSlot(slot));
        }
    }

    private static void fuzzTogether(Minecraft game, String name, BlockPos pos, boolean breakIt) throws Exception {
        Map<String, Integer> before = server(game, () -> {
            ServerLevel level = game.getSingleplayerServer().overworld();
            int side = -1;
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                player.teleportTo(level, pos.getX() + 0.5 + side, Y, pos.getZ() - 1.5, 0, 0);
                side = 1;
            }
            return everything(level);
        });
        sleep(300);
        server(game, () -> {
            for (ServerPlayer player : game.getSingleplayerServer().getPlayerList().getPlayers()) {
                player.openMenu((MenuProvider) game.getSingleplayerServer().overworld().getBlockEntity(pos));
            }
            return null;
        });
        clicks = 0;
        write("command", "fuzz " + name);
        fuzzing = true;
        sleep(breakIt ? 3000 : 9000);
        if (breakIt) {
            server(game, () -> game.getSingleplayerServer().overworld().destroyBlock(pos, true));
            sleep(1000);
            boolean closed = server(game, () -> game.getSingleplayerServer().getPlayerList().getPlayers().stream()
                    .allMatch(player -> player.containerMenu == player.inventoryMenu));
            check(name + " closes the menu", closed, "both players");
        }
        write("command", "calm " + name);
        fuzzing = false;
        sleep(600);
        Map<String, Integer> after = server(game, () -> {
            Map<String, Integer> items = everything(game.getSingleplayerServer().overworld());
            game.getSingleplayerServer().getPlayerList().getPlayers().forEach(ServerPlayer::closeContainer);
            return items;
        });
        check(name, before.equals(after) && clicks > 50, clicks + " clicks by the host, before " + before + ", after " + after);
    }

    // --- Host ---

    private static String world;

    private static void open(Minecraft game) throws Exception {
        await("world", () -> game.player != null && game.level != null && game.getSingleplayerServer() != null
                && !game.getSingleplayerServer().getPlayerList().getPlayers().isEmpty());
        server(game, () -> {
            var server = game.getSingleplayerServer();
            // Only for this computer and without accounts.
            server.setUsesAuthentication(false);
            server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), PORT);
            return null;
        });
    }

    private static void join(Minecraft game, String again) throws Exception {
        write("command", "join " + again);
        await("guest", () -> game.getSingleplayerServer().getPlayerList().getPlayerCount() == 2);
        sleep(4000);
    }

    private static void host(Minecraft game) throws Exception {
        world = "hardening" + System.currentTimeMillis();
        write("command", "wait");
        game.execute(() -> game.createWorldOpenFlows().createFreshLevel(world,
                new LevelSettings(world, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false), registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), game.screen));
        open(game);
        server(game, () -> {
            ServerPlayer player = game.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
            player.teleportTo(player.serverLevel(), 20, Y, -8, 0, 0);
            ScreenshotTour.build(player);
            ScreenshotTour.buildBelts(player);
            ScreenshotTour.buildMachines(player);
            ScreenshotTour.buildIncinerator(player);
            ScreenshotTour.buildSides(player.serverLevel());
            return null;
        });
        join(game, "1");
        twoPlayers(game);
        restart(game);
        halfLoaded(game);
        LogUtils.getLogger().info("HARDENING finished, {} failed", failed);
        write("command", "quit");
        sleep(500);
    }

    private static void twoPlayers(Minecraft game) throws Exception {
        compareViews(game, "views after joining", "view1");
        server(game, () -> {
            ServerLevel level = game.getSingleplayerServer().overworld();
            // Signals and a full gas tank keep the machines from using anything up.
            ScreenshotTour.set(level, SHREDDER, ModBlocks.SHREDDER.get());
            ScreenshotTour.set(level, SHREDDER.above(), Blocks.REDSTONE_BLOCK);
            ScreenshotTour.set(level, SCANNER, ModBlocks.WASTE_SCANNER.get());
            ScreenshotTour.digester(level, DIGESTER, 5, 6, 2, Tier.BASIC);
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                player.setGameMode(GameType.SURVIVAL);
                player.getInventory().clearContent();
                for (Item item : new Item[] {Items.ROTTEN_FLESH, Items.WHEAT, Items.OAK_LEAVES, Items.COBBLESTONE, Items.DIAMOND_SWORD}) {
                    for (int i = 0; i < (item == Items.DIAMOND_SWORD ? 1 : 4); i++) {
                        player.getInventory().add(new ItemStack(item, item.getDefaultMaxStackSize() == 1 ? 1 : 37));
                    }
                }
            }
            return null;
        });
        await("digester", () -> {
            try {
                return server(game, () -> game.getSingleplayerServer().overworld().getBlockEntity(CONTROLLER) instanceof DigesterBlockEntity digester && digester.isFormed());
            } catch (Exception problem) {
                return false;
            }
        });
        server(game, () -> {
            DigesterBlockEntity digester = (DigesterBlockEntity) game.getSingleplayerServer().overworld().getBlockEntity(CONTROLLER);
            // This batch stays in work, so the digester takes nothing while the items are counted.
            digester.trash().setStackInSlot(0, new ItemStack(Items.ROTTEN_FLESH, 4));
            digester.gas().fill(new FluidStack(ModFluids.BIOGAS.get(), Integer.MAX_VALUE), IFluidHandler.FluidAction.EXECUTE);
            return null;
        });
        sleep(500);
        fuzzTogether(game, "digester menu for two", CONTROLLER, false);
        fuzzTogether(game, "shredder menu for two", SHREDDER, false);
        fuzzTogether(game, "scanner menu for two", SCANNER, false);
        fuzzTogether(game, "shredder broken while in use", SHREDDER, true);
        fuzzTogether(game, "digester broken while in use", CONTROLLER, true);
        // Far away and back, then a fresh connection.
        moveAll(game, 3000);
        sleep(2500);
        moveAll(game, 20);
        sleep(4000);
        compareViews(game, "views after coming back", "view2");
        write("command", "leave 1");
        await("guest leaves", () -> game.getSingleplayerServer().getPlayerList().getPlayerCount() == 1);
        sleep(500);
        join(game, "2");
        moveAll(game, 20);
        sleep(2000);
        compareViews(game, "views after joining again", "view3");
    }

    private static void moveAll(Minecraft game, int x) throws Exception {
        server(game, () -> {
            for (ServerPlayer player : game.getSingleplayerServer().getPlayerList().getPlayers()) {
                player.setGameMode(GameType.CREATIVE);
                player.teleportTo(player.serverLevel(), x, Y, -8, 0, 0);
            }
            return null;
        });
    }

    /** Stops time, so that nothing moves on between the three looks. */
    private static void compareViews(Minecraft game, String name, String file) throws Exception {
        server(game, () -> {
            game.getSingleplayerServer().tickRateManager().setFrozen(true);
            return null;
        });
        sleep(700);
        write("command", "look " + file);
        await("guest looks", () -> Files.exists(DIR.resolve(file)));
        String guest = read(file);
        String host = game.submit(() -> describe(game.level)).get();
        String truth = server(game, () -> describe(game.getSingleplayerServer().overworld()));
        check(name + ", guest", difference(guest, truth).isEmpty() && !guest.isEmpty(), guest.lines().count() + " blocks " + difference(guest, truth));
        check(name + ", host", difference(host, truth).isEmpty(), difference(host, truth));
        server(game, () -> {
            game.getSingleplayerServer().tickRateManager().setFrozen(false);
            return null;
        });
        // Only clients know the shown height.
        String heights = heights(guest);
        check(name + ", fill levels", heights.equals(heights(host)) && heights.contains("height"), heights + " and " + heights(host));
    }

    private static String heights(String text) {
        return String.join("; ", text.lines().filter(line -> line.contains(" height ")).map(line -> line.substring(line.indexOf(" height ") + 1)).toList());
    }

    private static String difference(String seen, String truth) {
        var left = seen.lines().map(line -> line.replaceAll(" height .*", "")).toList();
        var right = truth.lines().toList();
        for (int i = 0; i < Math.max(left.size(), right.size()); i++) {
            String a = i < left.size() ? left.get(i) : "nothing";
            String b = i < right.size() ? right.get(i) : "nothing";
            if (!a.equals(b)) {
                return "sees [" + a + "] instead of [" + b + "]";
            }
        }
        return "";
    }

    // --- Restart ---

    private static final Map<BlockPos, CompoundTag> SAVED = new HashMap<>();
    private static String loaded;

    private static Map<BlockPos, CompoundTag> contents(ServerLevel level) {
        Map<BlockPos, CompoundTag> contents = new HashMap<>();
        for (int x = -1; x < 5; x++) {
            for (int z = -1; z < 1; z++) {
                level.getChunk(x, z).getBlockEntities().forEach((pos, blockEntity) -> contents.put(pos.immutable(), blockEntity.saveWithId(level.registryAccess())));
            }
        }
        return contents;
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        if (ROLE.equals("Host")) {
            SAVED.clear();
            SAVED.putAll(contents(event.getServer().overworld()));
        }
    }

    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        if (ROLE.equals("Host") && !SAVED.isEmpty()) {
            Map<BlockPos, CompoundTag> now = contents(event.getServer().overworld());
            StringBuilder text = new StringBuilder();
            SAVED.forEach((pos, tag) -> {
                if (!tag.equals(now.get(pos))) {
                    text.append(pos.toShortString()).append(": ").append(tag).append(" became ").append(now.get(pos)).append('\n');
                }
            });
            loaded = now.size() == SAVED.size() ? text.toString() : SAVED.size() + " became " + now.size();
        }
    }

    private static void restart(Minecraft game) throws Exception {
        for (int round = 1; round <= 2; round++) {
            sleep(3000);
            loaded = null;
            String before = server(game, () -> working(game.getSingleplayerServer().overworld()));
            game.submit(() -> leave(game)).get();
            await("title", () -> game.getSingleplayerServer() == null && game.level == null);
            game.execute(() -> game.createWorldOpenFlows().openWorld(world, () -> { }));
            open(game);
            check("restart " + round + " keeps everything", loaded != null && loaded.isEmpty(), SAVED.size() + " blocks with contents " + loaded);
            sleep(4000);
            String after = server(game, () -> working(game.getSingleplayerServer().overworld()));
            check("restart " + round + " goes on working", before.equals(after), before + " and " + after);
            join(game, "after restart " + round);
        }
        moveAll(game, 20);
        sleep(2000);
        compareViews(game, "views after the restart", "view4");
    }

    private static String working(ServerLevel level) {
        int plants = 0;
        for (BlockPos pos : BlockPos.betweenClosed(-8, Y, -16, 70, Y + 7, 8)) {
            if (level.getBlockEntity(pos) instanceof biogenic.multiblock.ControllerBlockEntity plant && plant.isFormed()) {
                plants++;
            }
        }
        return plants + " complete plants";
    }

    // --- Half loaded ---

    private static final int LEFT = 2050;
    private static final int RIGHT = 2175;
    private static final BlockPos FAR_DIGESTER = new BlockPos(2062, Y, 9);
    private static final BlockPos FAR_SHREDDER = new BlockPos(2079, Y, 7);

    private static BlockPos far(int x, int z) {
        return new BlockPos(x, Y, z);
    }

    private static BlockState facing(Block block, Direction direction) {
        return block.defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, direction);
    }

    private static void buildFar(ServerLevel level) {
        ScreenshotTour.set(level, far(LEFT, 1).above(), Blocks.BARREL);
        ScreenshotTour.set(level, far(LEFT, 1), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        for (int x = LEFT + 1; x < RIGHT; x++) {
            ScreenshotTour.set(level, far(x, 1), facing(ModBlocks.CONVEYOR_BELT.get(), Direction.EAST));
            ScreenshotTour.set(level, far(x, 3), ModBlocks.GAS_PIPE.get());
            ScreenshotTour.set(level, far(x, 5), ModBlocks.POWER_CABLE.get());
        }
        ScreenshotTour.set(level, far(RIGHT, 1), Blocks.BARREL);
        for (int x : new int[] {LEFT, RIGHT}) {
            ScreenshotTour.set(level, far(x, 3), facing(ModBlocks.GAS_TANK.get(), Direction.EAST));
            ScreenshotTour.set(level, far(x, 5), facing(ModBlocks.BATTERY.get(), Direction.EAST));
        }
        Container source = (Container) level.getBlockEntity(far(LEFT, 1).above());
        for (int slot = 0; slot < source.getContainerSize(); slot++) {
            source.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        ((GasTankBlockEntity) level.getBlockEntity(far(LEFT, 3))).insert(640_000, false);
        ((StorageBlockEntity) level.getBlockEntity(far(LEFT, 5))).insert(20_000_000, false);
        // Shredder at a chunk border, the belt runs on in the next one.
        ScreenshotTour.set(level, FAR_SHREDDER, facing(ModBlocks.SHREDDER.get(), Direction.EAST));
        MachineBlockEntity shredder = (MachineBlockEntity) level.getBlockEntity(FAR_SHREDDER);
        shredder.items().setStackInSlot(0, new ItemStack(Items.ROTTEN_FLESH, 64));
        ScreenshotTour.set(level, FAR_SHREDDER.west(), facing(ModBlocks.BATTERY.get(), Direction.EAST));
        ((StorageBlockEntity) level.getBlockEntity(FAR_SHREDDER.west())).insert(20_000_000, false);
        for (int i = 1; i < 6; i++) {
            ScreenshotTour.set(level, FAR_SHREDDER.east(i), facing(ModBlocks.CONVEYOR_BELT.get(), Direction.EAST));
        }
        ScreenshotTour.set(level, FAR_SHREDDER.east(6), Blocks.BARREL);
        // Digester right on a chunk border with its products on both sides.
        ScreenshotTour.digester(level, FAR_DIGESTER, 5, 6, 2, Tier.BASIC);
        ScreenshotTour.set(level, FAR_DIGESTER.west(), Blocks.BARREL);
        ScreenshotTour.set(level, FAR_DIGESTER.offset(5, 1, 0), facing(ModBlocks.GAS_TANK.get(), Direction.EAST));
    }

    private static int count(ServerLevel level, BlockPos pos, Item item) {
        return level.getBlockEntity(pos) instanceof Container container ? container.countItem(item) : 0;
    }

    /** Loads and unloads parts of long lines while they run. Nothing may get lost or appear. */
    private static void halfLoaded(Minecraft game) throws Exception {
        ServerLevel level = game.getSingleplayerServer().overworld();
        int first = LEFT >> 4;
        int chunks = (RIGHT >> 4) - first + 1;
        server(game, () -> {
            for (int i = 0; i < chunks; i++) {
                level.setChunkForced(first + i, 0, true);
                level.getChunk(first + i, 0);
            }
            buildFar(level);
            return null;
        });
        await("far digester", () -> {
            try {
                return server(game, () -> level.getBlockEntity(FAR_DIGESTER.offset(2, 1, 0)) instanceof DigesterBlockEntity digester && digester.isFormed());
            } catch (Exception problem) {
                return false;
            }
        });
        server(game, () -> ItemHandlerHelper.insertItemStacked(((DigesterBlockEntity) level.getBlockEntity(FAR_DIGESTER.offset(2, 1, 0))).trash(),
                new ItemStack(Items.ROTTEN_FLESH, 64), false));
        sleep(2000);
        int[] unloaded = new int[chunks];
        int partly = 0;
        for (int round = 0; round < 45; round++) {
            int keep = RANDOM.nextInt(4) == 0 ? -1 : RANDOM.nextInt(chunks);
            server(game, () -> {
                for (int i = 0; i < chunks; i++) {
                    level.setChunkForced(first + i, 0, i == keep || keep >= 0 && RANDOM.nextInt(12) == 0);
                }
                return null;
            });
            sleep(700 + RANDOM.nextInt(600));
            int missing = server(game, () -> {
                int count = 0;
                for (int i = 0; i < chunks; i++) {
                    if (level.getChunkSource().getChunkNow(first + i, 0) == null) {
                        unloaded[i]++;
                        count++;
                    }
                }
                return count;
            });
            partly += missing > 0 && missing < chunks ? 1 : 0;
        }
        check("chunks really unload", partly >= 15, partly + " times partly loaded, unloaded per chunk " + java.util.Arrays.toString(unloaded));
        String middle = server(game, () -> {
            for (int i = 0; i < chunks; i++) {
                level.setChunkForced(first + i, 0, true);
                level.getChunk(first + i, 0);
            }
            return count(level, far(RIGHT, 1), Items.COBBLESTONE) + " items, " + ((GasTankBlockEntity) level.getBlockEntity(far(RIGHT, 3))).amount() + " mB";
        });
        LogUtils.getLogger().info("HARDENING arrived so far: {}", middle);
        sleep(1500);
        server(game, () -> game.getSingleplayerServer().tickRateManager().requestGameToSprint(18_000));
        long end = System.currentTimeMillis() + 40_000;
        while (game.getSingleplayerServer().tickRateManager().isSprinting() && System.currentTimeMillis() < end) {
            sleep(200);
        }
        server(game, () -> {
            check("belt over 8 chunks", count(level, far(RIGHT, 1), Items.COBBLESTONE) == 1728, count(level, far(RIGHT, 1), Items.COBBLESTONE) + " of 1728 arrived");
            int gas = ((GasTankBlockEntity) level.getBlockEntity(far(RIGHT, 3))).amount();
            check("pipe over 8 chunks", gas == 640_000, gas + " of 640000 mB arrived");
            int energy = ((StorageBlockEntity) level.getBlockEntity(far(RIGHT, 5))).amount();
            check("cable over 8 chunks", energy == 20_000_000, energy + " of 20000000 FE arrived");
            int waste = count(level, FAR_SHREDDER.east(6), ModItems.SHREDDED_WASTE.get());
            check("shredder at the border", waste == 64, waste + " of 64 waste arrived");
            DigesterBlockEntity digester = (DigesterBlockEntity) level.getBlockEntity(FAR_DIGESTER.offset(2, 1, 0));
            int compost = count(level, FAR_DIGESTER.west(), ModItems.COMPOST.get());
            int made = ((GasTankBlockEntity) level.getBlockEntity(FAR_DIGESTER.offset(5, 1, 0))).amount() + digester.gas().getFluidAmount();
            check("digester over the border", compost == 16 && made == 128_000, compost + " of 16 compost, " + made + " of 128000 mB");
            return null;
        });
    }

    private HardeningTour() {
    }
}
