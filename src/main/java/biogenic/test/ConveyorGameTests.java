package biogenic.test;

import biogenic.Biogenic;
import biogenic.InfoSource;
import biogenic.conveyor.BeltBlock;
import biogenic.conveyor.BeltUpdate;
import biogenic.conveyor.CollectorBlockEntity;
import biogenic.conveyor.ConveyorBlock;
import biogenic.conveyor.ConveyorBlockEntity;
import biogenic.conveyor.ItemFilter;
import biogenic.conveyor.ScannerBlock;
import biogenic.conveyor.ScannerBlockEntity;
import biogenic.conveyor.Side;
import biogenic.menu.CollectorMenu;
import biogenic.menu.ScannerMenu;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModItems;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

@GameTestHolder(Biogenic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConveyorGameTests {
    private static final String ROOM = "test_room";
    private static final BlockPos SCANNER = new BlockPos(5, 1, 5);
    private static final BlockPos FRONT = SCANNER.east();
    private static final BlockPos LEFT = SCANNER.north();
    private static final BlockPos RIGHT = SCANNER.south();

    private static void place(GameTestHelper helper, BlockPos pos, Block block, Direction direction) {
        helper.setBlock(pos, block.defaultBlockState().setValue(BeltBlock.FACING, direction));
    }

    private static void belt(GameTestHelper helper, BlockPos pos, Direction direction) {
        place(helper, pos, ModBlocks.CONVEYOR_BELT.get(), direction);
    }

    /** Moves east. Barrels wait on all three exits. */
    private static ScannerBlockEntity scanner(GameTestHelper helper) {
        place(helper, SCANNER, ModBlocks.WASTE_SCANNER.get(), Direction.EAST);
        helper.setBlock(FRONT, Blocks.BARREL);
        helper.setBlock(LEFT, Blocks.BARREL);
        helper.setBlock(RIGHT, Blocks.BARREL);
        return helper.getBlockEntity(SCANNER);
    }

    @Nullable
    private static IItemHandler input(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), side);
    }

    private static int put(GameTestHelper helper, BlockPos pos, Direction side, ItemStack stack) {
        return stack.getCount() - input(helper, pos, side).insertItem(0, stack, false).getCount();
    }

    private static int count(GameTestHelper helper, BlockPos pos, Item item) {
        return helper.<BarrelBlockEntity>getBlockEntity(pos).countItem(item);
    }

    private static void fillUp(GameTestHelper helper, BlockPos pos) {
        BarrelBlockEntity barrel = helper.getBlockEntity(pos);
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            barrel.setItem(slot, new ItemStack(Items.STONE, 64));
        }
    }

    private static int onBelt(GameTestHelper helper, BlockPos pos) {
        return helper.<ConveyorBlockEntity>getBlockEntity(pos).items().stream().mapToInt(item -> item.stack().getCount()).sum();
    }

    private static void drop(GameTestHelper helper, BlockPos pos, ItemStack stack) {
        Vec3 place = helper.absoluteVec(Vec3.atBottomCenterOf(pos));
        helper.getLevel().addFreshEntity(new ItemEntity(helper.getLevel(), place.x, place.y + 0.3, place.z, stack, 0, 0, 0));
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    @GameTest(template = ROOM, timeoutTicks = 120)
    public static void beltsCurveAndClimb(GameTestHelper helper) {
        // East, two steps up, two steps down, around a corner to the south and into a barrel.
        int[] heights = {1, 1, 2, 3, 2, 1};
        for (int i = 0; i < heights.length; i++) {
            belt(helper, new BlockPos(2 + i, heights[i], 3), Direction.EAST);
        }
        BlockPos corner = new BlockPos(8, 1, 3);
        belt(helper, corner, Direction.SOUTH);
        helper.setBlock(corner.south(), Blocks.BARREL);
        ConveyorBlock.Shape[] shapes = {ConveyorBlock.Shape.STRAIGHT, ConveyorBlock.Shape.UP, ConveyorBlock.Shape.UP,
                ConveyorBlock.Shape.STRAIGHT, ConveyorBlock.Shape.DOWN, ConveyorBlock.Shape.DOWN};
        for (int i = 0; i < heights.length; i++) {
            shape(helper, new BlockPos(2 + i, heights[i], 3), shapes[i]);
        }
        shape(helper, corner, ConveyorBlock.Shape.RIGHT);
        put(helper, new BlockPos(2, 1, 3), Direction.WEST, new ItemStack(Items.WHEAT, 16));
        helper.startSequence().thenIdle(60).thenExecute(() ->
                check(helper, count(helper, corner.south(), Items.WHEAT) == 0, "7 blocks take more than 60 ticks")
        ).thenIdle(20).thenExecute(() ->
                check(helper, count(helper, corner.south(), Items.WHEAT) == 16, "the stack should have arrived")
        ).thenSucceed();
    }

    private static void shape(GameTestHelper helper, BlockPos pos, ConveyorBlock.Shape shape) {
        helper.assertBlockProperty(pos, ConveyorBlock.SHAPE, shape);
    }

    /** The result must not depend on the order in which belts are placed. */
    @GameTest(template = ROOM)
    public static void slopesFormInAnyOrder(GameTestHelper helper) {
        BlockPos low = new BlockPos(4, 1, 4);
        BlockPos high = low.east().above();
        BlockPos after = high.east().below();
        for (List<BlockPos> order : List.of(List.of(low, high, after), List.of(after, high, low), List.of(high, after, low), List.of(after, low, high))) {
            order.forEach(pos -> belt(helper, pos, Direction.EAST));
            shape(helper, low, ConveyorBlock.Shape.UP);
            shape(helper, high, ConveyorBlock.Shape.STRAIGHT);
            shape(helper, after, ConveyorBlock.Shape.DOWN);
            helper.setBlock(high, Blocks.AIR);
            shape(helper, low, ConveyorBlock.Shape.STRAIGHT);
            shape(helper, after, ConveyorBlock.Shape.STRAIGHT);
            order.forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        }
        // A belt on top turns the upper one into a slope itself, so nothing comes down anymore.
        belt(helper, high, Direction.EAST);
        belt(helper, after, Direction.EAST);
        shape(helper, after, ConveyorBlock.Shape.DOWN);
        belt(helper, after.above(2), Direction.EAST);
        shape(helper, after, ConveyorBlock.Shape.STRAIGHT);
        List.of(high, after, after.above(2)).forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        // Straight on wins over climbing, both for belts and inventories.
        belt(helper, low, Direction.EAST);
        belt(helper, high, Direction.NORTH);
        shape(helper, low, ConveyorBlock.Shape.UP);
        helper.setBlock(low.east(), Blocks.BARREL);
        shape(helper, low, ConveyorBlock.Shape.STRAIGHT);
        belt(helper, low.east(), Direction.EAST);
        shape(helper, low, ConveyorBlock.Shape.STRAIGHT);
        // Two belts on top of each other stay flat, even if the upper one ends first.
        belt(helper, low.above(), Direction.EAST);
        helper.setBlock(high, Blocks.AIR);
        shape(helper, low.east(), ConveyorBlock.Shape.STRAIGHT);
        helper.succeed();
    }

    /** A corner may be the first step of a slope. */
    @GameTest(template = ROOM)
    public static void slopesTakeFromTheSide(GameTestHelper helper) {
        BlockPos corner = new BlockPos(4, 1, 6);
        belt(helper, corner, Direction.NORTH);
        belt(helper, corner.west(), Direction.EAST);
        belt(helper, corner.north().above(), Direction.NORTH);
        helper.setBlock(corner.north(2).above(), Blocks.BARREL);
        shape(helper, corner, ConveyorBlock.Shape.UP);
        put(helper, corner.west(), Direction.WEST, new ItemStack(Items.WHEAT, 9));
        helper.runAfterDelay(45, () -> {
            check(helper, count(helper, corner.north(2).above(), Items.WHEAT) == 9, "the stack should be upstairs");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void curvesFollowTheirNeighbors(GameTestHelper helper) {
        BlockPos middle = new BlockPos(5, 2, 5);
        belt(helper, middle, Direction.NORTH);
        helper.assertBlockProperty(middle, ConveyorBlock.SHAPE, ConveyorBlock.Shape.STRAIGHT);
        belt(helper, middle.west(), Direction.EAST);
        helper.assertBlockProperty(middle, ConveyorBlock.SHAPE, ConveyorBlock.Shape.LEFT);
        // A slope that comes up from behind makes it straight again.
        BlockPos slope = middle.south().below();
        belt(helper, slope, Direction.NORTH);
        helper.assertBlockProperty(middle, ConveyorBlock.SHAPE, ConveyorBlock.Shape.STRAIGHT);
        helper.setBlock(slope, Blocks.AIR);
        helper.assertBlockProperty(middle, ConveyorBlock.SHAPE, ConveyorBlock.Shape.LEFT);
        belt(helper, middle.east(), Direction.WEST);
        helper.assertBlockProperty(middle, ConveyorBlock.SHAPE, ConveyorBlock.Shape.STRAIGHT);
        helper.setBlock(middle.west(), Blocks.AIR);
        helper.assertBlockProperty(middle, ConveyorBlock.SHAPE, ConveyorBlock.Shape.RIGHT);
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void redstoneStopsBelts(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        helper.setBlock(pos.east(), Blocks.BARREL);
        helper.setBlock(pos.north(), Blocks.REDSTONE_BLOCK);
        put(helper, pos, Direction.WEST, new ItemStack(Items.WHEAT, 5));
        helper.startSequence().thenIdle(30).thenExecute(() -> {
            check(helper, onBelt(helper, pos) == 5, "a powered belt should not move");
            helper.setBlock(pos.north(), Blocks.AIR);
        }).thenIdle(12).thenExecute(() ->
                check(helper, count(helper, pos.east(), Items.WHEAT) == 5, "it should move again")
        ).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 280)
    public static void fullBeltsLoseNothing(GameTestHelper helper) {
        BlockPos start = new BlockPos(3, 1, 3);
        for (int x = 0; x < 3; x++) {
            belt(helper, start.east(x), Direction.EAST);
        }
        BlockPos end = start.east(3);
        helper.setBlock(end, Blocks.BARREL);
        fillUp(helper, end);
        int[] sent = {0};
        helper.onEachTick(() -> {
            if (sent[0] < 40 && input(helper, start, Direction.WEST) != null) {
                sent[0] += put(helper, start, Direction.WEST, new ItemStack(Items.WHEAT, 1));
            }
        });
        helper.startSequence().thenIdle(80).thenExecute(() -> {
            check(helper, sent[0] == 3 * ConveyorBlockEntity.CAPACITY, "4 stacks per belt, got " + sent[0]);
            helper.<BarrelBlockEntity>getBlockEntity(end).clearContent();
        }).thenIdle(180).thenExecute(() ->
                check(helper, count(helper, end, Items.WHEAT) == 40, "all 40 should arrive, got " + count(helper, end, Items.WHEAT))
        ).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void joiningBeltsTakeTurns(GameTestHelper helper) {
        BlockPos join = new BlockPos(5, 1, 5);
        belt(helper, join, Direction.EAST);
        belt(helper, join.west(), Direction.EAST);
        belt(helper, join.north(), Direction.SOUTH);
        belt(helper, join.south(), Direction.NORTH);
        helper.setBlock(join.east(), Blocks.BARREL);
        helper.onEachTick(() -> {
            put(helper, join.west(), Direction.WEST, new ItemStack(Items.WHEAT));
            put(helper, join.north(), Direction.NORTH, new ItemStack(Items.CARROT));
            put(helper, join.south(), Direction.SOUTH, new ItemStack(Items.POTATO));
        });
        helper.runAfterDelay(180, () -> {
            int wheat = count(helper, join.east(), Items.WHEAT);
            int carrots = count(helper, join.east(), Items.CARROT);
            int potatoes = count(helper, join.east(), Items.POTATO);
            int least = Math.min(wheat, Math.min(carrots, potatoes));
            int most = Math.max(wheat, Math.max(carrots, potatoes));
            check(helper, least > 10 && most - least <= 2, "unfair: " + wheat + " " + carrots + " " + potatoes);
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void beltsTakeFromHoppersAndDrops(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        helper.setBlock(pos.east(), Blocks.BARREL);
        helper.setBlock(pos.above(), Blocks.HOPPER);
        helper.<HopperBlockEntity>getBlockEntity(pos.above()).setItem(0, new ItemStack(Items.WHEAT, 3));
        check(helper, input(helper, pos, Direction.EAST) == null, "nothing goes in at the end");
        check(helper, input(helper, pos, Direction.UP).extractItem(0, 64, false).isEmpty(), "belts give nothing back");
        BlockPos other = new BlockPos(3, 1, 7);
        belt(helper, other, Direction.EAST);
        helper.setBlock(other.east(), Blocks.BARREL);
        drop(helper, other, new ItemStack(Items.IRON_HELMET));
        helper.runAfterDelay(60, () -> {
            check(helper, count(helper, pos.east(), Items.WHEAT) == 3, "hopper items should arrive");
            check(helper, count(helper, other.east(), Items.IRON_HELMET) == 1, "dropped items should ride along");
            helper.assertItemEntityNotPresent(Items.IRON_HELMET);
            helper.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 260)
    public static void beltsCarrySmallStacks(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        belt(helper, pos.east(), Direction.EAST);
        helper.setBlock(pos.east(2), Blocks.BARREL);
        ItemStack rest = input(helper, pos, Direction.WEST).insertItem(0, new ItemStack(Items.WHEAT, 64), false);
        check(helper, rest.getCount() == 48 && onBelt(helper, pos) == 16, "only 16 items per place, left " + rest);
        // A whole stack thrown on the belt is taken bit by bit.
        BlockPos other = pos.south(3);
        belt(helper, other, Direction.EAST);
        helper.setBlock(other.east(), Blocks.BARREL);
        drop(helper, other, new ItemStack(Items.CARROT, 64));
        int[] start = {0};
        helper.onEachTick(() -> put(helper, pos, Direction.WEST, new ItemStack(Items.WHEAT, 64)));
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            check(helper, count(helper, other.east(), Items.CARROT) == 64, "all carrots should arrive, got " + count(helper, other.east(), Items.CARROT));
            start[0] = count(helper, pos.east(2), Items.WHEAT);
        }).thenIdle(100).thenExecute(() -> {
            int perSecond = (count(helper, pos.east(2), Items.WHEAT) - start[0]) / 5;
            LogUtils.getLogger().info("one belt moves {} items per second", perSecond);
            check(helper, perSecond >= 60 && perSecond <= 100, "about 80 items per second, got " + perSecond);
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void beltContentsAreKept(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        put(helper, pos, Direction.WEST, new ItemStack(Items.WHEAT, 15));
        helper.startSequence().thenIdle(12).thenExecute(() -> {
            put(helper, pos, Direction.WEST, new ItemStack(Items.IRON_INGOT, 7));
            var saved = helper.<ConveyorBlockEntity>getBlockEntity(pos).saveWithoutMetadata(level.registryAccess());
            ConveyorBlockEntity copy = new ConveyorBlockEntity(helper.absolutePos(pos), helper.getBlockState(pos));
            copy.loadWithComponents(saved, level.registryAccess());
            check(helper, copy.items().size() == 2 && copy.items().getFirst().stack().getCount() == 15
                    && copy.items().getFirst().position() > copy.items().getLast().position(), "contents should survive saving");
            helper.setBlock(pos, Blocks.AIR);
        }).thenIdle(2).thenExecute(() -> {
            helper.assertItemEntityCountIs(Items.WHEAT, pos, 2, 15);
            helper.assertItemEntityCountIs(Items.IRON_INGOT, pos, 2, 7);
        }).thenSucceed();
    }

    /** Single player never turns packets into bytes, so this has to be checked on its own. */
    @GameTest(template = ROOM)
    public static void updatesSurviveTheNetwork(GameTestHelper helper) {
        ScannerBlockEntity scanner = scanner(helper);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(17);
        put(helper, SCANNER, Direction.WEST, sword);
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),
                helper.getLevel().registryAccess(), net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        BeltUpdate.STREAM_CODEC.encode(buffer, new BeltUpdate(scanner.getBlockPos(), true, false, scanner.items()));
        LogUtils.getLogger().info("belt update with one stack takes {} bytes", buffer.readableBytes());
        BeltUpdate read = BeltUpdate.STREAM_CODEC.decode(buffer);
        var item = read.items().getFirst();
        check(helper, buffer.readableBytes() == 0 && read.held() && !read.blocked() && read.pos().equals(scanner.getBlockPos()), "wrong header");
        check(helper, ItemStack.matches(item.stack(), sword) && item.from() == Side.BACK && item.to() == Side.RIGHT, "wrong stack");
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void emptyHandTakesFromBelt(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        put(helper, pos, Direction.WEST, new ItemStack(Items.WHEAT, 15));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.useBlock(pos, player);
        check(helper, player.getInventory().countItem(Items.WHEAT) == 15 && onBelt(helper, pos) == 0, "player should have the wheat");
        helper.succeed();
    }

    // --- Scanner ---

    @GameTest(template = ROOM, timeoutTicks = 120)
    public static void scannerKeepsTrashOnTheMainBelt(GameTestHelper helper) {
        ScannerBlockEntity scanner = scanner(helper);
        List<ItemStack> load = new ArrayList<>(List.of(new ItemStack(Items.ROTTEN_FLESH, 9), new ItemStack(Items.IRON_INGOT, 2),
                new ItemStack(Items.WHEAT, 5), new ItemStack(Items.IRON_HELMET)));
        helper.onEachTick(() -> {
            if (!load.isEmpty() && put(helper, SCANNER, Direction.WEST, load.getFirst()) > 0) {
                load.removeFirst();
            }
        });
        helper.startSequence().thenIdle(50).thenExecute(() -> {
            check(helper, count(helper, FRONT, Items.ROTTEN_FLESH) == 9 && count(helper, FRONT, Items.WHEAT) == 5, "trash goes forward");
            check(helper, count(helper, RIGHT, Items.IRON_INGOT) == 2 && count(helper, RIGHT, Items.IRON_HELMET) == 1, "the rest goes right");
            check(helper, helper.<BarrelBlockEntity>getBlockEntity(LEFT).isEmpty(), "nothing goes left");
            scanner.setRest(Side.FRONT);
            check(helper, scanner.rest() == Side.RIGHT, "the rest must never follow the trash");
            scanner.setRest(Side.LEFT);
            load.add(new ItemStack(Items.BONE, 3));
        }).thenIdle(20).thenExecute(() -> check(helper, count(helper, LEFT, Items.BONE) == 3, "the rest goes left now")).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void scannerFiltersInOrder(GameTestHelper helper) {
        ScannerBlockEntity scanner = scanner(helper);
        scanner.setCustom(true);
        ItemStack ore = new ItemStack(Items.IRON_ORE);
        while (!ItemFilter.matches(ore, new ItemStack(Items.DIAMOND_ORE))) {
            ore = ItemFilter.cycle(ore, 1);
            check(helper, !ItemFilter.matches(ore, new ItemStack(Items.WHEAT)), "ran past the ore group");
        }
        scanner.filters().setItem(3, ore);
        scanner.filters().setItem(9, new ItemStack(Items.DIAMOND_ORE));
        scanner.filters().setItem(10, new ItemStack(Items.IRON_SWORD));
        // One step back from the item itself is its mod.
        scanner.filters().setItem(26, ItemFilter.cycle(new ItemStack(ModItems.GEAR.get()), -1));
        ItemStack damaged = new ItemStack(Items.IRON_SWORD);
        damaged.setDamageValue(50);
        check(helper, scanner.route(damaged) == Side.FRONT, "damage does not matter");
        scanner.setRest(Side.FRONT);
        check(helper, scanner.route(new ItemStack(Items.DIAMOND_ORE)) == Side.LEFT, "left wins over forward");
        check(helper, scanner.route(new ItemStack(ModItems.WRENCH.get())) == Side.RIGHT, "everything from the mod goes right");
        check(helper, scanner.route(new ItemStack(Items.WHEAT)) == Side.FRONT, "rest goes forward");
        scanner.setCustom(false);
        check(helper, scanner.rest() == Side.RIGHT, "each mode has its own rest");
        var saved = scanner.saveWithoutMetadata(helper.getLevel().registryAccess());
        ScannerBlockEntity copy = new ScannerBlockEntity(helper.absolutePos(SCANNER), helper.getBlockState(SCANNER));
        copy.loadWithComponents(saved, helper.getLevel().registryAccess());
        copy.setCustom(true);
        check(helper, copy.route(new ItemStack(Items.DIAMOND_ORE)) == Side.LEFT && copy.rest() == Side.FRONT, "filters survive saving");
        helper.succeed();
    }

    @GameTest(template = ROOM, timeoutTicks = 260)
    public static void scannerWaitsOrOverflows(GameTestHelper helper) {
        ScannerBlockEntity scanner = scanner(helper);
        fillUp(helper, FRONT);
        BlockState state = helper.getBlockState(SCANNER);
        helper.startSequence().thenExecute(() -> put(helper, SCANNER, Direction.WEST, new ItemStack(Items.WHEAT, 6))).thenIdle(70).thenExecute(() -> {
            check(helper, onBelt(helper, SCANNER) == 6, "without overflow it waits");
            check(helper, state.getAnalogOutputSignal(helper.getLevel(), helper.absolutePos(SCANNER)) == 15, "comparators should see it");
            check(helper, info(scanner).contains("Blocked"), info(scanner));
            scanner.setOverflow(true);
        }).thenIdle(15).thenExecute(() -> {
            check(helper, count(helper, RIGHT, Items.WHEAT) == 6, "overflow goes to the rest side");
            check(helper, state.getAnalogOutputSignal(helper.getLevel(), helper.absolutePos(SCANNER)) == 0, "not blocked anymore");
            // Room for 6 of 16, the remaining 10 have to turn around.
            helper.<BarrelBlockEntity>getBlockEntity(FRONT).setItem(0, new ItemStack(Items.WHEAT, 58));
            put(helper, SCANNER, Direction.WEST, new ItemStack(Items.WHEAT, 16));
        }).thenIdle(80).thenExecute(() -> {
            check(helper, count(helper, FRONT, Items.WHEAT) == 64, "forward fills up first");
            check(helper, count(helper, RIGHT, Items.WHEAT) == 16, "the remainder overflows, got " + count(helper, RIGHT, Items.WHEAT));
        }).thenSucceed();
    }

    private static String info(InfoSource source) {
        List<String> lines = new ArrayList<>();
        source.addInfo(line -> lines.add(line.getString()));
        return String.join("; ", lines);
    }

    @GameTest(template = ROOM)
    public static void filterSlotsNeverUseUpItems(GameTestHelper helper) {
        ScannerBlockEntity scanner = scanner(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ScannerMenu menu = (ScannerMenu) scanner.createMenu(1, player.getInventory(), player);
        menu.setCarried(new ItemStack(Items.IRON_ORE, 30));
        menu.clicked(4, 0, ClickType.PICKUP, player);
        check(helper, scanner.filters().getItem(4).isEmpty(), "filters are locked in waste mode");
        menu.clickMenuButton(player, ScannerMenu.BUTTON_CUSTOM);
        menu.clicked(4, 0, ClickType.PICKUP, player);
        check(helper, menu.getCarried().getCount() == 30 && scanner.filters().getItem(4).getCount() == 1, "only a sample is stored");
        for (ClickType type : ClickType.values()) {
            if (type != ClickType.PICKUP) {
                menu.clicked(4, 0, type, player);
            }
        }
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(4, 0, ClickType.PICKUP_ALL, player);
        menu.clicked(4, 0, ClickType.THROW, player);
        check(helper, menu.getCarried().isEmpty() && player.getInventory().isEmpty(), "samples must never become real items");
        check(helper, !scanner.filters().getItem(4).isEmpty(), "the sample stays");
        ItemStack before = scanner.filters().getItem(4).copy();
        menu.clickMenuButton(player, ScannerMenu.BUTTON_CYCLE + 4 * 2 + 1);
        check(helper, !ItemStack.isSameItemSameComponents(before, scanner.filters().getItem(4)), "scrolling changes the match");
        menu.clicked(4, 0, ClickType.PICKUP, player);
        check(helper, scanner.filters().getItem(4).isEmpty(), "an empty hand clears the filter");
        check(helper, !menu.clickMenuButton(player, 9999) && !menu.clickMenuButton(player, -5), "unknown buttons do nothing");
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void scannerClosesUnusedSides(GameTestHelper helper) {
        place(helper, SCANNER, ModBlocks.WASTE_SCANNER.get(), Direction.EAST);
        sides(helper, false, false, false);
        belt(helper, LEFT, Direction.NORTH);
        sides(helper, true, false, false);
        belt(helper, LEFT, Direction.SOUTH);
        sides(helper, false, false, false);
        helper.setBlock(RIGHT, Blocks.BARREL);
        belt(helper, FRONT.below(), Direction.EAST);
        sides(helper, false, true, true);
        helper.setBlock(FRONT.below(), Blocks.AIR);
        helper.setBlock(RIGHT, Blocks.STONE);
        sides(helper, false, false, false);
        helper.succeed();
    }

    private static void sides(GameTestHelper helper, boolean left, boolean front, boolean right) {
        helper.assertBlockProperty(SCANNER, ScannerBlock.LEFT, left);
        helper.assertBlockProperty(SCANNER, ScannerBlock.FRONT, front);
        helper.assertBlockProperty(SCANNER, ScannerBlock.RIGHT, right);
    }

    // --- Riding ---

    @GameTest(template = ROOM)
    public static void thrownItemsRideAtOnce(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        scanner(helper);
        Vec3 place = helper.absoluteVec(Vec3.atBottomCenterOf(pos));
        ItemEntity thrown = new ItemEntity(helper.getLevel(), place.x, place.y + 0.6, place.z, new ItemStack(Items.WHEAT, 5), 0, 0, 0);
        thrown.setPickUpDelay(40);
        ItemEntity display = new ItemEntity(helper.getLevel(), place.x, place.y + 0.6, place.z, new ItemStack(Items.CARROT), 0, 0, 0);
        display.setNeverPickUp();
        helper.getLevel().addFreshEntity(thrown);
        helper.getLevel().addFreshEntity(display);
        drop(helper, SCANNER, new ItemStack(Items.POTATO, 3));
        helper.runAfterDelay(20, () -> {
            check(helper, onBelt(helper, pos) == 5, "the belt should not wait for the pickup delay");
            check(helper, display.isAlive(), "items for show stay");
            check(helper, count(helper, FRONT, Items.POTATO) == 3, "scanners take loose items, too");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void fullBeltsLeaveItemsLying(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        helper.onEachTick(() -> put(helper, pos, Direction.WEST, new ItemStack(Items.STONE)));
        helper.startSequence().thenIdle(40).thenExecute(() -> drop(helper, pos, new ItemStack(Items.WHEAT))).thenIdle(30)
                .thenExecute(() -> helper.assertItemEntityPresent(Items.WHEAT, pos, 0.6)).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 160)
    public static void mobsRideUntilTheScanner(GameTestHelper helper) {
        // East, around a corner to the south, up a slope and against the arch.
        for (int x = 2; x < 5; x++) {
            belt(helper, new BlockPos(x, 1, 2), Direction.EAST);
        }
        belt(helper, new BlockPos(5, 1, 2), Direction.SOUTH);
        belt(helper, new BlockPos(5, 1, 3), Direction.SOUTH);
        belt(helper, new BlockPos(5, 1, 4), Direction.SOUTH);
        belt(helper, new BlockPos(5, 2, 5), Direction.SOUTH);
        belt(helper, new BlockPos(5, 2, 6), Direction.SOUTH);
        place(helper, new BlockPos(5, 2, 7), ModBlocks.WASTE_SCANNER.get(), Direction.SOUTH);
        belt(helper, new BlockPos(5, 2, 8), Direction.SOUTH);
        var pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(2, 2, 2));
        helper.startSequence().thenIdle(25).thenExecute(() -> {
            double x = helper.relativeVec(pig.position()).x;
            check(helper, x > 3.8 && x < 5.2, "about 2 blocks per second, but is at " + x);
        }).thenIdle(95).thenExecute(() -> {
            Vec3 at = helper.relativeVec(pig.position());
            check(helper, Math.abs(at.x - 5.5) < 0.5 && at.y > 2.1 && at.z > 6.4 && at.z < 7.1, "should hang at the scanner, but is at " + at);
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void topOfTheScannerStandsStill(GameTestHelper helper) {
        place(helper, SCANNER, ModBlocks.WASTE_SCANNER.get(), Direction.EAST);
        belt(helper, FRONT, Direction.EAST);
        // The arch is only 4 pixels wide, so the pig hangs over the open belt a bit.
        var pig = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(SCANNER.getX() + 0.5, SCANNER.getY() + 1, SCANNER.getZ() + 0.5));
        double start = pig.getX();
        helper.runAfterDelay(30, () -> {
            check(helper, Math.abs(pig.getX() - start) < 0.05 && helper.relativeVec(pig.position()).y > SCANNER.getY() + 0.9,
                    "should stay on top, but moved to " + helper.relativeVec(pig.position()));
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void poweredBeltsPullNobody(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        belt(helper, pos, Direction.EAST);
        helper.setBlock(pos.below(), Blocks.REDSTONE_BLOCK);
        var pig = helper.spawnWithNoFreeWill(EntityType.PIG, pos.above());
        helper.runAfterDelay(30, () -> {
            check(helper, Math.abs(helper.relativeVec(pig.position()).x - 3.5) < 0.1, "should stand still");
            helper.succeed();
        });
    }

    // --- Collector ---

    @GameTest(template = ROOM)
    public static void collectorRespectsRangeAndDelay(GameTestHelper helper) {
        BlockPos pos = new BlockPos(7, 2, 7);
        helper.setBlock(pos.below(), Blocks.BARREL);
        helper.setBlock(pos, ModBlocks.WASTE_COLLECTOR.get());
        CollectorBlockEntity collector = helper.getBlockEntity(pos);
        check(helper, collector.range() == 8, "starts with the full range");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var menu = collector.createMenu(1, player.getInventory(), player);
        for (int i = 0; i < 20; i++) {
            menu.clickMenuButton(player, CollectorMenu.BUTTON_LESS);
        }
        check(helper, collector.range() == 1, "never below one");
        menu.clickMenuButton(player, CollectorMenu.BUTTON_MORE);
        menu.clickMenuButton(player, CollectorMenu.BUTTON_MORE);
        for (BlockPos ground : BlockPos.betweenClosed(1, 0, 1, 14, 0, 14)) {
            helper.setBlock(ground, Blocks.STONE);
        }
        drop(helper, new BlockPos(5, 1, 7), new ItemStack(Items.WHEAT, 4));
        drop(helper, new BlockPos(13, 1, 7), new ItemStack(Items.CARROT, 4));
        Vec3 place = helper.absoluteVec(new Vec3(8.5, 1.2, 9.5));
        ItemEntity fresh = new ItemEntity(helper.getLevel(), place.x, place.y, place.z, new ItemStack(Items.POTATO), 0, 0, 0);
        fresh.setNeverPickUp();
        helper.getLevel().addFreshEntity(fresh);
        helper.runAfterDelay(20, () -> {
            check(helper, count(helper, pos.below(), Items.WHEAT) == 4, "close items are collected");
            check(helper, count(helper, pos.below(), Items.CARROT) == 0, "items out of range stay");
            check(helper, count(helper, pos.below(), Items.POTATO) == 0, "items nobody may pick up stay");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void collectorWorksBesideBelts(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, ModBlocks.WASTE_COLLECTOR.get());
        CollectorBlockEntity collector = helper.getBlockEntity(pos);
        collector.setRange(2);
        check(helper, info(collector).contains("Needs a belt"), info(collector));
        belt(helper, pos.east(), Direction.EAST);
        helper.setBlock(pos.east(2), Blocks.BARREL);
        check(helper, !info(collector).contains("Needs a belt"), info(collector));
        drop(helper, pos.above(), new ItemStack(Items.WHEAT, 5));
        helper.startSequence().thenIdle(30).thenExecute(() -> {
            check(helper, count(helper, pos.east(2), Items.WHEAT) == 5, "should start the belt");
            helper.setBlock(pos.below(), Blocks.BARREL);
            drop(helper, pos.above(), new ItemStack(Items.CARROT, 5));
        }).thenIdle(30).thenExecute(() -> check(helper, count(helper, pos.below(), Items.CARROT) == 5
                && count(helper, pos.east(2), Items.CARROT) == 0, "below comes first")).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void collectorWorksBelowBelts(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, ModBlocks.WASTE_COLLECTOR.get());
        helper.<CollectorBlockEntity>getBlockEntity(pos).setRange(2);
        belt(helper, pos.above(), Direction.EAST);
        helper.setBlock(pos.above().east(), Blocks.BARREL);
        drop(helper, pos.west(), new ItemStack(Items.WHEAT, 5));
        helper.runAfterDelay(30, () -> {
            check(helper, count(helper, pos.above().east(), Items.WHEAT) == 5, "should put items on the belt above");
            helper.succeed();
        });
    }

    /** What a monster farm drops has to end up as gas or in the extra barrel, without losing a single item. */
    @GameTest(template = ROOM, timeoutTicks = 900)
    public static void farmToDigester(GameTestHelper helper) {
        BlockPos start = new BlockPos(1, 1, 3);
        belt(helper, start, Direction.EAST);
        helper.setBlock(start.above(), ModBlocks.WASTE_COLLECTOR.get());
        belt(helper, start.east(), Direction.EAST);
        BlockPos scan = start.east(2);
        place(helper, scan, ModBlocks.WASTE_SCANNER.get(), Direction.EAST);
        helper.setBlock(scan.south(), Blocks.BARREL);
        belt(helper, scan.east(), Direction.EAST);
        BlockPos corner = scan.offset(2, -1, -1);
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(2, 2, 2))) {
            helper.setBlock(pos, pos.equals(corner.offset(1, 1, 1)) ? Blocks.AIR : ModBlocks.PLANT_CASING.get());
        }
        helper.setBlock(corner.offset(0, 1, 1), ModBlocks.ITEM_PORT.get());
        helper.setBlock(corner.offset(2, 1, 1), ModBlocks.GAS_PORT.get());
        BlockPos controller = corner.offset(1, 1, 0);
        place(helper, controller, ModBlocks.DIGESTER_CONTROLLER.get(), Direction.NORTH);
        int[] ticks = {0};
        helper.onEachTick(() -> {
            if (ticks[0]++ < 400 && ticks[0] % 20 == 0) {
                drop(helper, start.above(3), new ItemStack(ticks[0] % 100 == 0 ? Items.IRON_INGOT : Items.ROTTEN_FLESH));
            }
        });
        helper.runAfterDelay(850, () -> {
            biogenic.multiblock.DigesterBlockEntity digester = helper.getBlockEntity(controller);
            check(helper, count(helper, scan.south(), Items.IRON_INGOT) == 4, "4 iron, got " + count(helper, scan.south(), Items.IRON_INGOT));
            check(helper, count(helper, scan.south(), Items.ROTTEN_FLESH) == 0, "no trash in the extra barrel");
            check(helper, digester.compostCount() == 4 && digester.trashCount() == 0, "16 flesh make 4 compost, got "
                    + digester.compostCount() + " and " + digester.trashCount() + " left");
            helper.succeed();
        });
    }

    /** Small circles, so every belt keeps moving. */
    @GameTest(template = ROOM)
    public static void thousandBeltsAreCheap(GameTestHelper helper) {
        List<ConveyorBlockEntity> belts = new ArrayList<>();
        Direction[] circle = {Direction.EAST, Direction.SOUTH, Direction.NORTH, Direction.WEST};
        for (int y = 1; y < 11; y += 2) {
            for (int x = 1; x < 15; x += 2) {
                for (int z = 1; z < 15; z += 2) {
                    for (int i = 0; i < 4; i++) {
                        BlockPos pos = new BlockPos(x + i % 2, y, z + i / 2);
                        belt(helper, pos, circle[i]);
                        ConveyorBlockEntity belt = helper.getBlockEntity(pos);
                        belt.input(null).insertItem(0, new ItemStack(Items.WHEAT, 16), false);
                        belts.add(belt);
                    }
                }
            }
        }
        helper.startSequence().thenIdle(20).thenExecute(() -> {
            var level = helper.getLevel();
            long before = System.nanoTime();
            for (int round = 0; round < 200; round++) {
                for (ConveyorBlockEntity belt : belts) {
                    tick(level, belt);
                }
            }
            double millis = (System.nanoTime() - before) / 200 / 1e6;
            LogUtils.getLogger().info("{} belts take {} ms per tick", belts.size(), millis);
            check(helper, millis < 5, belts.size() + " belts take " + millis + " ms per tick");
            int total = belts.stream().flatMap(belt -> belt.items().stream()).mapToInt(item -> item.stack().getCount()).sum();
            check(helper, total == belts.size() * 16, "nothing may get lost, got " + total);
            belts.forEach(belt -> level.setBlock(belt.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
            helper.killAllEntitiesOfClass(ItemEntity.class);
        }).thenSucceed();
    }

    private static void tick(net.minecraft.world.level.Level level, ConveyorBlockEntity belt) {
        BlockState state = belt.getBlockState();
        @SuppressWarnings("unchecked")
        var ticker = (net.minecraft.world.level.block.entity.BlockEntityTicker<ConveyorBlockEntity>)
                state.getTicker(level, (net.minecraft.world.level.block.entity.BlockEntityType<ConveyorBlockEntity>) belt.getType());
        ticker.tick(level, belt.getBlockPos(), state, belt);
    }

    private ConveyorGameTests() {
    }
}
