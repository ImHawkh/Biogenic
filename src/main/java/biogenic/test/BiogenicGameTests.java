package biogenic.test;

import biogenic.Biogenic;
import biogenic.GasValue;
import biogenic.InfoSource;
import biogenic.Tier;
import biogenic.menu.DigesterMenu;
import biogenic.multiblock.ControllerBlock;
import biogenic.multiblock.DigesterBlockEntity;
import biogenic.multiblock.ItemPortBlock;
import biogenic.multiblock.PowerPlantBlockEntity;
import biogenic.network.PipeBlock;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@GameTestHolder(Biogenic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BiogenicGameTests {
    private static final String ROOM = "test_room";
    /** Lowest corner of the digester in all tests. */
    private static final BlockPos DIGESTER = new BlockPos(1, 1, 5);
    private static final BlockPos CONTROLLER = DIGESTER.offset(1, 1, 0);
    private static final BlockPos INPUT = DIGESTER.offset(0, 1, 0);
    private static final BlockPos OUTPUT = DIGESTER.offset(0, 0, 1);
    private static final BlockPos GAS = DIGESTER.offset(2, 1, 1);

    /** Any size, controller given relative to the corner. Input and gas port sit on the left side wall. */
    private static void buildDigester(GameTestHelper helper, BlockPos corner, int width, int height, int depth, BlockPos controller) {
        BlockPos top = corner.offset(width - 1, height - 1, depth - 1);
        for (BlockPos pos : BlockPos.betweenClosed(corner, top)) {
            boolean hollow = pos.getX() > corner.getX() && pos.getX() < top.getX() && pos.getY() > corner.getY()
                    && pos.getY() < top.getY() && pos.getZ() > corner.getZ() && pos.getZ() < top.getZ();
            helper.setBlock(pos, hollow ? Blocks.AIR : ModBlocks.PLANT_CASING.get());
        }
        helper.setBlock(corner.offset(0, 1, 1), ModBlocks.ITEM_PORT.get());
        helper.setBlock(corner.offset(0, 1, 2), ModBlocks.GAS_PORT.get());
        helper.setBlock(corner.offset(controller), ModBlocks.DIGESTER_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
    }

    private static void fill(GameTestHelper helper, ItemStack stack) {
        ItemHandlerHelper.insertItemStacked(digester(helper).trash(), stack, false);
    }

    private static void buildDigester(GameTestHelper helper, int height) {
        for (BlockPos pos : BlockPos.betweenClosed(DIGESTER, DIGESTER.offset(2, height - 1, 2))) {
            boolean hollow = pos.getX() == DIGESTER.getX() + 1 && pos.getZ() == DIGESTER.getZ() + 1
                    && pos.getY() > DIGESTER.getY() && pos.getY() < DIGESTER.getY() + height - 1;
            helper.setBlock(pos, hollow ? Blocks.AIR : pos.getY() % 2 == 0 ? ModBlocks.PLANT_GLASS.get() : ModBlocks.PLANT_CASING.get());
        }
        helper.setBlock(INPUT, ModBlocks.ITEM_PORT.get());
        helper.setBlock(OUTPUT, ModBlocks.ITEM_PORT.get().defaultBlockState().setValue(ItemPortBlock.OUTPUT, true));
        helper.setBlock(GAS, ModBlocks.GAS_PORT.get());
        helper.setBlock(CONTROLLER, ModBlocks.DIGESTER_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
    }

    /** Facing north, the controller sits in the middle of the lower front row. Gas goes in on the left, energy out on the right. */
    private static BlockPos buildPowerPlant(GameTestHelper helper, BlockPos corner) {
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(2, 1, 1))) {
            helper.setBlock(pos, ModBlocks.PLANT_CASING.get());
        }
        helper.setBlock(corner, ModBlocks.GAS_PORT.get());
        helper.setBlock(corner.offset(2, 0, 0), ModBlocks.ENERGY_PORT.get());
        helper.setBlock(corner.offset(1, 1, 0), ModBlocks.FLYWHEEL.get());
        helper.setBlock(corner.offset(1, 0, 0), ModBlocks.POWER_PLANT_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
        return corner.offset(1, 0, 0);
    }

    private static DigesterBlockEntity digester(GameTestHelper helper) {
        return helper.getBlockEntity(CONTROLLER);
    }

    private static IItemHandler items(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.NORTH);
    }

    private static int insert(GameTestHelper helper, ItemStack stack) {
        return stack.getCount() - ItemHandlerHelper.insertItem(items(helper, INPUT), stack, false).getCount();
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void digesterWorksInBatches(GameTestHelper helper) {
        buildDigester(helper, 3);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            check(helper, digester(helper).isFormed(), "digester should be complete");
            check(helper, insert(helper, new ItemStack(Items.ROTTEN_FLESH, 3)) == 3, "flesh should fit");
        }).thenIdle(10).thenExecute(() -> {
            check(helper, digester(helper).trashCount() == 3, "3 flesh are not enough for a batch");
            check(helper, digester(helper).status() == DigesterBlockEntity.Status.NEEDS_MORE, "should wait for more");
            insert(helper, new ItemStack(Items.ROTTEN_FLESH, 2));
        }).thenIdle(80).thenExecute(() -> {
            check(helper, digester(helper).trashCount() == 1, "4 flesh should be taken at once");
            check(helper, digester(helper).compostCount() == 0, "compost only comes at the end");
            int gas = digester(helper).gas().getFluidAmount();
            check(helper, gas > 3200 && gas < 4800, "half the gas after half the time, got " + gas);
        }).thenIdle(82).thenExecute(() -> {
            check(helper, digester(helper).gas().getFluidAmount() == 8000, "4 flesh give 8000 mB after 8 seconds, got "
                    + digester(helper).gas().getFluidAmount());
            check(helper, digester(helper).compostCount() == 1, "one compost per batch");
        }).thenSucceed();
    }

    // The default timeout is 100 ticks, longer tests set their own.
    @GameTest(template = ROOM, timeoutTicks = 100)
    public static void digesterOnlyTakesOrganicTrash(GameTestHelper helper) {
        buildDigester(helper, 3);
        helper.runAfterDelay(5, () -> {
            for (var item : List.of(Items.COBBLESTONE, Items.IRON_INGOT, Items.BONE, Items.LEATHER, Items.OAK_LOG)) {
                check(helper, insert(helper, new ItemStack(item)) == 0, item + " should be refused");
            }
            check(helper, insert(helper, new ItemStack(Items.OAK_LEAVES)) == 1, "leaves should be accepted");
            check(helper, items(helper, INPUT).extractItem(0, 1, false).isEmpty(), "input must not give trash back");
            check(helper, items(helper, OUTPUT).insertItem(0, new ItemStack(Items.WHEAT), false).getCount() == 1,
                    "output must not take trash");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void digesterSizes(GameTestHelper helper) {
        BlockPos corner = new BlockPos(1, 1, 5);
        helper.startSequence().thenExecute(() -> buildDigester(helper, corner, 5, 4, 5, new BlockPos(3, 2, 0))).thenIdle(3)
                .thenExecute(() -> {
                    DigesterBlockEntity digester = helper.getBlockEntity(corner.offset(3, 2, 0));
                    check(helper, digester.volume() == 3 * 2 * 3, "5x5x4 should hold 18 stacks, got " + digester.volume());
                })
                .thenExecute(() -> buildDigester(helper, corner, 7, 10, 7, new BlockPos(1, 8, 0))).thenIdle(3)
                .thenExecute(() -> {
                    DigesterBlockEntity digester = helper.getBlockEntity(corner.offset(1, 8, 0));
                    check(helper, digester.volume() == DigesterBlockEntity.MAX_VOLUME, "7x7x10, got " + digester.volume());
                    helper.setBlock(corner.offset(5, 7, 6), Blocks.AIR);
                }).thenIdle(3).thenExecute(() -> {
                    DigesterBlockEntity digester = helper.getBlockEntity(corner.offset(1, 8, 0));
                    check(helper, helper.absolutePos(corner.offset(5, 7, 6)).equals(digester.problemPos()),
                            "should point at the hole, but points at " + digester.problemPos());
                }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void hintsFollowTheFloor(GameTestHelper helper) {
        BlockPos corner = new BlockPos(1, 1, 5);
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(4, 0, 4))) {
            helper.setBlock(pos, ModBlocks.PLANT_CASING.get());
        }
        BlockPos controller = corner.offset(2, 1, 0);
        helper.setBlock(controller, ModBlocks.DIGESTER_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
        helper.runAfterDelay(3, () -> {
            DigesterBlockEntity digester = helper.getBlockEntity(controller);
            check(helper, helper.absolutePos(corner.above()).equals(digester.problemPos()),
                    "a 5x5 floor should give hints for a 5x5 digester, but points at " + digester.problemPos());
            helper.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void biggestDigesterRate(GameTestHelper helper) {
        BlockPos corner = new BlockPos(1, 1, 5);
        buildDigester(helper, corner, 7, 10, 7, new BlockPos(3, 1, 0));
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            DigesterBlockEntity digester = helper.getBlockEntity(corner.offset(3, 1, 0));
            ItemHandlerHelper.insertItemStacked(digester.trash(), new ItemStack(Items.ROTTEN_FLESH, 64), false);
            ItemHandlerHelper.insertItemStacked(digester.trash(), new ItemStack(Items.ROTTEN_FLESH, 64), false);
        }).thenIdle(162).thenExecute(() -> {
            DigesterBlockEntity digester = helper.getBlockEntity(corner.offset(3, 1, 0));
            check(helper, digester.compostCount() == 26, "26 batches at once, got " + digester.compostCount());
            int gas = digester.gas().getFluidAmount();
            check(helper, gas >= 208_000 && gas < 212_000, "208,000 mB in 8 seconds, got " + gas);
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void bigDigesterRunsSeveralBatches(GameTestHelper helper) {
        BlockPos corner = new BlockPos(1, 1, 5);
        BlockPos controller = corner.offset(2, 1, 0);
        buildDigester(helper, corner, 5, 5, 5, new BlockPos(2, 1, 0));
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            DigesterBlockEntity digester = helper.getBlockEntity(controller);
            // 27 hollow blocks make 4 batches at once, so 20 of 36 flesh stay behind.
            ItemHandlerHelper.insertItemStacked(digester.trash(), new ItemStack(Items.ROTTEN_FLESH, 36), false);
        }).thenIdle(30).thenExecute(() -> {
            DigesterBlockEntity digester = helper.getBlockEntity(controller);
            check(helper, digester.batches() == 4 && digester.trashCount() == 20, "batches " + digester.batches());
        }).thenIdle(133).thenExecute(() -> {
            DigesterBlockEntity digester = helper.getBlockEntity(controller);
            check(helper, digester.compostCount() == 4, "expected 4 compost, got " + digester.compostCount());
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void switchesKeepTheDigesterRunning(GameTestHelper helper) {
        buildDigester(helper, 3);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            digester(helper).gas().setFluid(new FluidStack(ModFluids.BIOGAS.get(), 80_000));
            for (int slot = 0; slot < DigesterBlockEntity.COMPOST_SLOTS; slot++) {
                digester(helper).compost().setStackInSlot(slot, new ItemStack(ModItems.COMPOST.get(), 64));
            }
            fill(helper, new ItemStack(Items.ROTTEN_FLESH, 8));
        }).thenIdle(5).thenExecute(() -> {
            check(helper, digester(helper).status() == DigesterBlockEntity.Status.COMPOST_FULL, "compost is full");
            digester(helper).toggleDestroyCompost();
        }).thenIdle(5).thenExecute(() -> {
            check(helper, digester(helper).status() == DigesterBlockEntity.Status.GAS_FULL, "gas is full");
            digester(helper).toggleDestroyGas();
        }).thenIdle(165).thenExecute(() -> {
            check(helper, digester(helper).trashCount() == 0, "second batch should have started");
            check(helper, digester(helper).gas().getFluidAmount() == 80_000, "stored gas stays");
            check(helper, digester(helper).compostCount() == 192, "stored compost stays");
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void powerPlantGrows(GameTestHelper helper) {
        BlockPos corner = new BlockPos(3, 1, 5);
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(4, 2, 3))) {
            boolean hollow = pos.getX() > 3 && pos.getX() < 7 && pos.getY() == 2 && pos.getZ() > 5 && pos.getZ() < 8;
            helper.setBlock(pos, hollow ? Blocks.AIR : ModBlocks.PLANT_CASING.get());
        }
        for (int x : new int[]{0, 2, 4}) {
            helper.setBlock(corner.offset(x, 2, 0), ModBlocks.FLYWHEEL.get());
        }
        helper.setBlock(corner.offset(0, 1, 2), ModBlocks.GAS_PORT.get());
        helper.setBlock(corner.offset(4, 1, 2), ModBlocks.ENERGY_PORT.get());
        BlockPos controller = corner.offset(1, 1, 0);
        helper.setBlock(controller, ModBlocks.POWER_PLANT_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            PowerPlantBlockEntity plant = helper.getBlockEntity(controller);
            check(helper, plant.size() == 9, "3 flywheels in a 4 deep plant make 9, got " + plant.size());
            plant.gas().fill(new FluidStack(ModFluids.BIOGAS.get(), 1000), IFluidHandler.FluidAction.EXECUTE);
        }).thenIdle(2).thenExecute(() -> {
            PowerPlantBlockEntity plant = helper.getBlockEntity(controller);
            check(helper, plant.energyPerTick() == 9 * 10 * 100, "got " + plant.energyPerTick());
            helper.setBlock(corner.offset(2, 2, 3), ModBlocks.FLYWHEEL.get());
        }).thenIdle(3).thenExecute(() -> {
            PowerPlantBlockEntity plant = helper.getBlockEntity(controller);
            check(helper, helper.absolutePos(corner.offset(2, 2, 3)).equals(plant.problemPos()), "flywheel in the back");
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void itemPortsMoveOnTheirOwn(GameTestHelper helper) {
        buildDigester(helper, 3);
        BlockPos source = INPUT.north();
        BlockPos target = OUTPUT.west();
        helper.setBlock(source, Blocks.CHEST);
        helper.setBlock(target, Blocks.BARREL);
        ChestBlockEntity chest = helper.getBlockEntity(source);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 5));
        chest.setItem(1, new ItemStack(Items.ROTTEN_FLESH, 64));
        helper.startSequence().thenIdle(65).thenExecute(() -> {
            int left = chest.getItem(1).getCount();
            check(helper, chest.getItem(0).getCount() == 5, "cobblestone is no trash");
            check(helper, left <= 44 && left >= 24, "about 10 items per second, left " + left);
        }).thenIdle(120).thenExecute(() -> {
            BarrelBlockEntity barrel = helper.getBlockEntity(target);
            check(helper, barrel.getItem(0).is(ModItems.COMPOST.get()), "compost should land in the barrel");
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void pipeSizesLimitTheFlow(GameTestHelper helper) {
        BlockPos plant = buildPowerPlant(helper, new BlockPos(9, 1, 5));
        helper.setBlock(new BlockPos(9, 1, 5), ModBlocks.GAS_PORTS.get(Tier.ELITE).get());
        for (int x = 4; x < 9; x++) {
            helper.setBlock(new BlockPos(x, 1, 5), ModBlocks.GAS_PIPES.get(Tier.ADVANCED).get());
        }
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            check(helper, fillPipe(helper, new BlockPos(4, 1, 5), 5000) == 1000, "advanced pipes move 1000 mB per tick");
            helper.setBlock(new BlockPos(6, 1, 5), ModBlocks.GAS_PIPE.get());
            helper.assertBlockProperty(new BlockPos(6, 1, 5), PipeBlock.WEST, true);
            helper.assertBlockProperty(new BlockPos(5, 1, 5), PipeBlock.EAST, true);
        }).thenIdle(2).thenExecute(() -> check(helper, fillPipe(helper, new BlockPos(4, 1, 5), 5000) == 250,
                "the small pipe in the middle sets the limit"))
                .thenExecute(() -> check(helper, helper.<PowerPlantBlockEntity>getBlockEntity(plant).isFormed(), "elite port is a port"))
                .thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void everythingDescribesItself(GameTestHelper helper) {
        buildDigester(helper, 3);
        BlockPos lonely = new BlockPos(8, 1, 8);
        helper.setBlock(lonely, ModBlocks.POWER_PLANT_CONTROLLER.get());
        helper.setBlock(GAS.east(), ModBlocks.GAS_PIPE.get());
        BlockPos sink = GAS.east().east();
        helper.setBlock(sink, ModBlocks.GAS_PORT.get());
        helper.startSequence().thenIdle(5).thenExecute(() -> fill(helper, new ItemStack(Items.ROTTEN_FLESH, 9))).thenIdle(5)
                .thenExecute(() -> {
                    String digester = info(helper, CONTROLLER);
                    check(helper, digester.contains("Producing 1,000 mB/s") && digester.contains("Batches: 1 / 1")
                            && digester.contains("5 x Rotten Flesh") && digester.contains("Biogas: "), digester);
                    check(helper, info(helper, GAS).contains("/ 5,000 mB/s"), info(helper, GAS));
                    check(helper, info(helper, INPUT).contains("Input") && info(helper, OUTPUT).contains("Compost"), info(helper, INPUT));
                    check(helper, info(helper, GAS.east()).contains("Empty"), info(helper, GAS.east()));
                    check(helper, info(helper, sink).contains("Not part"), info(helper, sink));
                    check(helper, info(helper, lonely).contains("missing"), info(helper, lonely));
                }).thenSucceed();
    }

    private static String info(GameTestHelper helper, BlockPos pos) {
        List<String> lines = new ArrayList<>();
        ((InfoSource) helper.<BlockEntity>getBlockEntity(pos)).addInfo(line -> lines.add(line.getString()));
        return String.join("; ", lines);
    }

    private static int fillPipe(GameTestHelper helper, BlockPos pos, int amount) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(pos), Direction.UP)
                .fill(new FluidStack(ModFluids.BIOGAS.get(), amount), IFluidHandler.FluidAction.EXECUTE);
    }

    @GameTest(template = ROOM)
    public static void brokenWallStopsDigester(GameTestHelper helper) {
        buildDigester(helper, 4);
        BlockPos wall = DIGESTER.offset(2, 3, 2);
        helper.startSequence().thenIdle(5)
                .thenExecute(() -> check(helper, digester(helper).isFormed(), "should be complete"))
                .thenExecute(() -> helper.setBlock(wall, Blocks.AIR)).thenIdle(2)
                .thenExecute(() -> check(helper, !digester(helper).isFormed(), "should stop without the wall"))
                .thenExecute(() -> check(helper, insert(helper, new ItemStack(Items.WHEAT)) == 0, "port should be closed"))
                .thenExecute(() -> helper.setBlock(wall, ModBlocks.PLANT_GLASS.get())).thenIdle(2)
                .thenExecute(() -> check(helper, digester(helper).isFormed(), "should work again"))
                .thenExecute(() -> helper.setBlock(DIGESTER.offset(1, 2, 1), Blocks.STONE)).thenIdle(45)
                .thenExecute(() -> check(helper, !digester(helper).isFormed(), "blocked inside should stop it"))
                .thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void brokenControllerDropsTrash(GameTestHelper helper) {
        buildDigester(helper, 3);
        helper.startSequence().thenIdle(5)
                .thenExecute(() -> fill(helper, new ItemStack(Items.WHEAT, 40)))
                .thenExecute(() -> helper.setBlock(CONTROLLER, Blocks.AIR)).thenIdle(2)
                .thenExecute(() -> helper.assertItemEntityCountIs(Items.WHEAT, CONTROLLER, 4, 40))
                .thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void contentsSurviveSaving(GameTestHelper helper) {
        buildDigester(helper, 3);
        helper.startSequence().thenIdle(5)
                .thenExecute(() -> insert(helper, new ItemStack(Items.ROTTEN_FLESH, 10))).thenIdle(135)
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = digester(helper).saveWithoutMetadata(registries);
                    DigesterBlockEntity copy = new DigesterBlockEntity(BlockPos.ZERO, digester(helper).getBlockState());
                    copy.loadWithComponents(saved, registries);
                    check(helper, copy.saveWithoutMetadata(registries).equals(saved), "saved data changed: " + saved);
                    check(helper, copy.trash().getStackInSlot(0).getCount() == 6, "trash lost");
                    check(helper, copy.gas().getFluidAmount() > 5600, "gas lost");
                }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 2500)
    public static void hopperToPowerCable(GameTestHelper helper) {
        buildDigester(helper, 6);
        BlockPos plant = buildPowerPlant(helper, new BlockPos(6, 1, 5));
        // Gas pipe from the digester over the front to the power plant.
        for (BlockPos pos : List.of(GAS.east(), GAS.east().north(), GAS.east().north().below())) {
            helper.setBlock(pos, ModBlocks.GAS_PIPE.get());
        }
        helper.setBlock(new BlockPos(5, 1, 5), ModBlocks.GAS_PIPE.get());
        BlockPos sink = new BlockPos(12, 1, 5);
        helper.setBlock(sink, Blocks.TARGET);
        for (int x = 9; x < 12; x++) {
            helper.setBlock(new BlockPos(x, 1, 5), ModBlocks.POWER_CABLE.get());
        }
        helper.setBlock(INPUT.north(), Blocks.HOPPER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.SOUTH));
        HopperBlockEntity hopper = helper.getBlockEntity(INPUT.north());
        hopper.setItem(0, new ItemStack(Items.ROTTEN_FLESH, 10));
        helper.succeedWhen(() -> {
            PowerPlantBlockEntity power = helper.getBlockEntity(plant);
            check(helper, power.isFormed(), "power plant should be complete");
            int energy = TestEnergySink.at(helper.absolutePos(sink)).getEnergyStored();
            // 2 batches of 4 flesh, 2000 mB each, 100 FE per mB. Two flesh stay behind.
            check(helper, energy == 1_600_000, "expected 1600000 FE at the machine, got " + energy);
        });
    }

    @GameTest(template = ROOM)
    public static void gasPipesShareEvenly(GameTestHelper helper) {
        List<PowerPlantBlockEntity> plants = new ArrayList<>();
        for (int z : new int[]{3, 8}) {
            BlockPos corner = new BlockPos(6, 1, z);
            BlockPos controller = buildPowerPlant(helper, corner);
            plants.add(helper.getBlockEntity(controller));
        }
        for (int z = 3; z <= 8; z++) {
            helper.setBlock(new BlockPos(5, 1, z), ModBlocks.GAS_PIPE.get());
        }
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            IFluidHandler pipe = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                    helper.absolutePos(new BlockPos(5, 1, 5)), Direction.WEST);
            int moved = pipe.fill(new FluidStack(ModFluids.BIOGAS.get(), 200), IFluidHandler.FluidAction.EXECUTE);
            check(helper, moved == 200, "all gas should arrive, moved " + moved);
            check(helper, plants.get(0).gas().getFluidAmount() == 100 && plants.get(1).gas().getFluidAmount() == 100, "uneven split");
            check(helper, pipe.fill(new FluidStack(ModFluids.BIOGAS.get(), 80), IFluidHandler.FluidAction.EXECUTE) == 50,
                    "throughput limit of 250 mB per tick");
            check(helper, pipe.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 10),
                    IFluidHandler.FluidAction.EXECUTE) == 0, "water does not belong in a gas pipe");
        }).thenIdle(1).thenExecute(() -> {
            helper.setBlock(new BlockPos(5, 1, 6), Blocks.AIR);
            int before = plants.get(1).gas().getFluidAmount();
            IFluidHandler pipe = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                    helper.absolutePos(new BlockPos(5, 1, 5)), Direction.WEST);
            check(helper, pipe.fill(new FluidStack(ModFluids.BIOGAS.get(), 10), IFluidHandler.FluidAction.EXECUTE) == 10, "first half still works");
            check(helper, plants.get(1).gas().getFluidAmount() == before, "second half is cut off");
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void pipesConnectHoweverTheyArePlaced(GameTestHelper helper) {
        BlockPos pipe = new BlockPos(5, 2, 5);
        helper.setBlock(pipe.east(), ModBlocks.GAS_PORT.get());
        helper.setBlock(pipe.west(), ModBlocks.ENERGY_PORT.get());
        helper.setBlock(pipe, ModBlocks.GAS_PIPE.get());
        helper.setBlock(pipe.above(), ModBlocks.GAS_PIPE.get());
        helper.assertBlockProperty(pipe, PipeBlock.EAST, true);
        helper.assertBlockProperty(pipe, PipeBlock.WEST, false);
        helper.assertBlockProperty(pipe, PipeBlock.UP, true);
        helper.setBlock(pipe.above(), Blocks.STONE);
        helper.assertBlockProperty(pipe, PipeBlock.UP, false);
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void wrenchSwitchesItemPort(GameTestHelper helper) {
        BlockPos port = new BlockPos(5, 1, 5);
        helper.setBlock(port, ModBlocks.ITEM_PORT.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        BlockPos target = helper.absolutePos(port);
        wrench.getItem().onItemUseFirst(wrench, new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.NORTH, target, false)));
        helper.assertBlockProperty(port, ItemPortBlock.OUTPUT, true);
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void shiftClickSortsTrash(GameTestHelper helper) {
        buildDigester(helper, 3);
        helper.runAfterDelay(5, () -> {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.getInventory().setItem(9, new ItemStack(Items.WHEAT, 64));
            player.getInventory().setItem(10, new ItemStack(Items.COBBLESTONE, 64));
            var menu = digester(helper).createMenu(1, player.getInventory(), player);
            // Slots 0 to 11 show trash, 12 to 14 compost, 15 and up the player inventory.
            menu.quickMoveStack(player, 15);
            menu.quickMoveStack(player, 16);
            check(helper, digester(helper).trash().getStackInSlot(0).getCount() == 64, "wheat should move into the digester");
            check(helper, player.getInventory().getItem(0).is(Items.COBBLESTONE), "cobblestone should move to the hotbar");
            check(helper, !menu.getSlot(1).mayPlace(new ItemStack(Items.WHEAT)), "second layer is locked at height 3");
            menu.quickMoveStack(player, 0);
            check(helper, player.getInventory().countItem(Items.WHEAT) == 64, "wheat should come back");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void menuScrollsThroughAllSlots(GameTestHelper helper) {
        BlockPos corner = new BlockPos(1, 1, 5);
        buildDigester(helper, corner, 7, 10, 7, new BlockPos(3, 1, 0));
        helper.runAfterDelay(3, () -> {
            DigesterBlockEntity digester = helper.getBlockEntity(corner.offset(3, 1, 0));
            digester.trash().setStackInSlot(199, new ItemStack(Items.BREAD, 7));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            var menu = (DigesterMenu) digester.createMenu(1, player.getInventory(), player);
            check(helper, menu.lastRow() == 47, "50 rows, 3 visible, got " + menu.lastRow());
            menu.clickMenuButton(player, DigesterMenu.BUTTON_SCROLL + 9999);
            check(helper, menu.getSlot(11).getItem().is(Items.BREAD), "last slot should be visible");
            menu.quickMoveStack(player, 11);
            check(helper, digester.trash().getStackInSlot(199).isEmpty(), "bread should be in the inventory");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void portServesOnlyOnePlant(GameTestHelper helper) {
        BlockPos first = buildPowerPlant(helper, new BlockPos(2, 1, 5));
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            // Shares the energy port of the first plant as its own left column.
            BlockPos corner = new BlockPos(4, 1, 5);
            for (BlockPos pos : BlockPos.betweenClosed(corner.offset(1, 0, 0), corner.offset(2, 1, 1))) {
                helper.setBlock(pos, ModBlocks.PLANT_CASING.get());
            }
            helper.setBlock(corner.offset(2, 0, 0), ModBlocks.GAS_PORT.get());
            helper.setBlock(corner.offset(1, 1, 0), ModBlocks.FLYWHEEL.get());
            helper.setBlock(corner.offset(1, 0, 0), ModBlocks.POWER_PLANT_CONTROLLER.get().defaultBlockState()
                    .setValue(ControllerBlock.FACING, Direction.NORTH));
        }).thenIdle(5).thenExecute(() -> {
            check(helper, helper.<PowerPlantBlockEntity>getBlockEntity(first).isFormed(), "first plant keeps its port");
            check(helper, !helper.<PowerPlantBlockEntity>getBlockEntity(new BlockPos(5, 1, 5)).isFormed(), "second must not take it");
        }).thenExecute(() -> helper.setBlock(first, Blocks.AIR)).thenIdle(5).thenExecute(() ->
                check(helper, helper.<PowerPlantBlockEntity>getBlockEntity(new BlockPos(5, 1, 5)).isFormed(), "port is free now")
        ).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void craftingNeverCreatesGas(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        var level = helper.getLevel();
        for (RecipeHolder<CraftingRecipe> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            ItemStack result = holder.value().getResultItem(level.registryAccess());
            int out = GasValue.of(result) * result.getCount();
            int in = 0;
            for (Ingredient ingredient : holder.value().getIngredients()) {
                int cheapest = Integer.MAX_VALUE;
                for (ItemStack option : ingredient.getItems()) {
                    cheapest = Math.min(cheapest, GasValue.of(option));
                }
                in += cheapest == Integer.MAX_VALUE ? 0 : cheapest;
            }
            if (out > in) {
                problems.add(holder.id() + " " + in + " -> " + out);
            }
        }
        check(helper, problems.isEmpty(), "recipes that create gas: " + problems);
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void everyBlockHasDropRecipeAndName(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var entry : ModItems.ITEMS.getEntries()) {
            boolean craftable = entry == ModItems.COMPOST || entry == ModItems.SHREDDED_WASTE || entry == ModItems.ROUGH_DIAMOND
                    || ModItems.SCRAPS.containsValue(entry) || level.getRecipeManager().byKey(entry.getId()).isPresent();
            check(helper, craftable, "no recipe for " + entry.getId());
        }
        for (var entry : ModBlocks.BLOCKS.getEntries()) {
            BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
            Block block = entry.get();
            var drops = Block.getDrops(block.defaultBlockState(), level, pos, null);
            check(helper, drops.size() == 1 && drops.getFirst().is(block.asItem()), "wrong drop for " + BuiltInRegistries.BLOCK.getKey(block));
        }
        helper.succeed();
    }
}
