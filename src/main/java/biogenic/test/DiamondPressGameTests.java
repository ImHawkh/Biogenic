package biogenic.test;

import static biogenic.test.MachineGameTests.check;
import static biogenic.test.MachineGameTests.count;
import static biogenic.test.MachineGameTests.gas;
import static biogenic.test.MachineGameTests.info;
import static biogenic.test.MachineGameTests.items;
import static biogenic.test.MachineGameTests.machine;
import static biogenic.test.MachineGameTests.upgrade;

import biogenic.Biogenic;
import biogenic.conveyor.BeltBlock;
import biogenic.machine.DiamondPressBlockEntity;
import biogenic.machine.MachineBlock;
import biogenic.machine.MachineBlockEntity;
import biogenic.machine.MachineBlockEntity.Status;
import biogenic.menu.MachineMenu;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.storage.BatteryBlockEntity;
import biogenic.storage.GasTankBlockEntity;
import biogenic.storage.StorageBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** How machines find their output, and the diamond press. */
@GameTestHolder(Biogenic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DiamondPressGameTests {
    private static final String ROOM = "test_room";
    private static final BlockPos POS = new BlockPos(5, 1, 5);

    private static void belt(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, ModBlocks.CONVEYOR_BELT.get().defaultBlockState().setValue(BeltBlock.FACING, facing));
    }

    private static Direction front(GameTestHelper helper) {
        return helper.getBlockState(POS).getValue(MachineBlock.FACING);
    }

    private static int insert(GameTestHelper helper, ItemStack stack) {
        return stack.getCount() - ItemHandlerHelper.insertItemStacked(items(helper, POS, Direction.UP), stack, false).getCount();
    }

    private static int fill(GameTestHelper helper, Fluid fluid, int amount) {
        return gas(helper, POS, Direction.UP).fill(new FluidStack(fluid, amount), IFluidHandler.FluidAction.EXECUTE);
    }

    private static DiamondPressBlockEntity press(GameTestHelper helper, int energy) {
        return (DiamondPressBlockEntity) machine(helper, POS, ModBlocks.DIAMOND_PRESS.get(), energy);
    }

    private static void wrench(GameTestHelper helper, Player player) {
        ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        wrench.getItem().onItemUseFirst(wrench, new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(helper.absolutePos(POS)), Direction.UP, helper.absolutePos(POS), false)));
    }

    // --- Sides ---

    /** Trash from the left, energy from behind, the front points at nothing. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void machineFindsBeltsAndCables(GameTestHelper helper) {
        MachineBlockEntity shredder = machine(helper, POS, ModBlocks.SHREDDER.get(), 0);
        belt(helper, POS.west(), Direction.EAST);
        belt(helper, POS.north(), Direction.NORTH);
        helper.setBlock(POS.north(2), Blocks.BARREL);
        helper.setBlock(POS.south(), ModBlocks.POWER_CABLE.get());
        helper.setBlock(POS.south(2), ModBlocks.BATTERY.get().defaultBlockState().setValue(StorageBlock.FACING, Direction.NORTH));
        helper.<BatteryBlockEntity>getBlockEntity(POS.south(2)).insert(1_000_000, false);
        items(helper, POS.west(), Direction.UP).insertItem(0, new ItemStack(Items.ROTTEN_FLESH, 2), false);
        helper.startSequence().thenIdle(8).thenExecute(() -> check(helper, front(helper) == Direction.NORTH, "front is " + front(helper)))
                .thenIdle(132).thenExecute(() -> {
                    int made = count(helper, POS.north(2), ModItems.SHREDDED_WASTE.get());
                    check(helper, made == 2, "expected 2 waste, got " + made);
                    check(helper, helper.getBlockEntity(POS) == shredder && shredder.energy().getEnergyStored() > 0, "energy comes in");
                }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void beltThatPointsAtTheMachineIsNoOutput(GameTestHelper helper) {
        machine(helper, POS, ModBlocks.DISMANTLER.get(), 0);
        belt(helper, POS.east(), Direction.WEST);
        belt(helper, POS.south(), Direction.NORTH);
        helper.setBlock(POS.west(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        helper.startSequence().thenIdle(8).thenExecute(() -> {
            check(helper, front(helper) == Direction.EAST, "nothing to turn to, but front is " + front(helper));
            // Passes by, the products can join it.
            belt(helper, POS.south(), Direction.EAST);
        }).thenIdle(8).thenExecute(() -> {
            check(helper, front(helper) == Direction.SOUTH, "should join the belt, front is " + front(helper));
            helper.setBlock(POS.south(), Blocks.AIR);
            belt(helper, POS.north(), Direction.NORTH);
        }).thenIdle(8).thenExecute(() -> check(helper, front(helper) == Direction.NORTH, "should follow the belt, front is " + front(helper)))
                .thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void beltThatLeadsAwayGoesFirst(GameTestHelper helper) {
        machine(helper, POS, ModBlocks.DISMANTLER.get(), 0);
        belt(helper, POS.south(), Direction.EAST);
        belt(helper, POS.west(), Direction.SOUTH);
        belt(helper, POS.north(), Direction.NORTH);
        helper.runAfterDelay(8, () -> {
            check(helper, front(helper) == Direction.NORTH, "front is " + front(helper));
            helper.succeed();
        });
    }

    /** A front in use stays, the wrench goes on to the next side that takes something. */
    @GameTest(template = ROOM)
    public static void wrenchChoosesBetweenOutputs(GameTestHelper helper) {
        machine(helper, POS, ModBlocks.DISMANTLER.get(), 0);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS.east(), Blocks.BARREL);
        belt(helper, POS.south(), Direction.NORTH);
        helper.setBlock(POS.west(), Blocks.BARREL);
        belt(helper, POS.north(), Direction.NORTH);
        helper.startSequence().thenIdle(8).thenExecute(() -> {
            check(helper, front(helper) == Direction.EAST, "the barrel is in use, front is " + front(helper));
            wrench(helper, player);
        }).thenIdle(8).thenExecute(() -> {
            check(helper, front(helper) == Direction.WEST, "skips the belt that brings things, front is " + front(helper));
            wrench(helper, player);
        }).thenIdle(8).thenExecute(() -> {
            check(helper, front(helper) == Direction.NORTH, "front is " + front(helper));
            wrench(helper, player);
        }).thenIdle(8).thenExecute(() -> check(helper, front(helper) == Direction.EAST, "back to the barrel, front is " + front(helper)))
                .thenSucceed();
    }

    // --- Diamond press ---

    /** Three times the speed, 400 ticks. */
    @GameTest(template = ROOM, timeoutTicks = 500)
    public static void pressMakesADiamond(GameTestHelper helper) {
        DiamondPressBlockEntity press = press(helper, 0);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        upgrade(helper, player, ModItems.ADVANCED_UPGRADE.get());
        upgrade(helper, player, ModItems.ELITE_UPGRADE.get());
        helper.setBlock(POS.east(), Blocks.BARREL);
        // The tank only gives carbon dioxide through the pipe.
        helper.setBlock(POS.west(), ModBlocks.GAS_PIPES.get(biogenic.Tier.ELITE).get());
        helper.setBlock(POS.west(2), ModBlocks.GAS_TANK.get().defaultBlockState().setValue(StorageBlock.FACING, Direction.EAST));
        GasTankBlockEntity tank = helper.getBlockEntity(POS.west(2));
        tank.handler(Direction.WEST).fill(new FluidStack(ModFluids.CARBON_DIOXIDE.get(), 100_000), IFluidHandler.FluidAction.EXECUTE);
        check(helper, insert(helper, new ItemStack(Items.COAL, 6)) == 6, "takes coal");
        int[] used = new int[1];
        helper.onEachTick(() -> used[0] += press.energy().receiveEnergy(100_000, false));
        helper.startSequence().thenIdle(380).thenExecute(() -> {
            check(helper, count(helper, POS.east(), Items.DIAMOND) == 0 && press.status() == Status.WORKING, "too fast, " + press.status());
        }).thenIdle(65).thenExecute(() -> {
            check(helper, count(helper, POS.east(), Items.DIAMOND) == 1, "expected a diamond, " + info(press));
            check(helper, press.status() == Status.NEEDS_COAL && info(press).contains("Coal: 2 / 576"), info(press));
            check(helper, info(press).contains("Carbon Dioxide: 36,000 / 128,000 mB") && tank.amount() == 0, info(press));
            int energy = used[0] - press.energy().getEnergyStored();
            check(helper, energy >= 2_000_000 && energy < 2_010_000, "used " + energy);
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void pressTakesOnlyCoalAndCarbonDioxide(GameTestHelper helper) {
        DiamondPressBlockEntity press = press(helper, 400_000);
        check(helper, insert(helper, new ItemStack(Items.CHARCOAL)) == 0 && insert(helper, new ItemStack(Items.COAL_BLOCK)) == 0
                && insert(helper, new ItemStack(Items.DIAMOND)) == 0, "only coal");
        check(helper, fill(helper, ModFluids.BIOGAS.get(), 100) == 0, "no biogas");
        check(helper, fill(helper, ModFluids.CARBON_DIOXIDE.get(), 63_999) == 63_999, "takes carbon dioxide");
        check(helper, gas(helper, POS, Direction.DOWN).drain(100, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "gives none back");
        insert(helper, new ItemStack(Items.COAL, 3));
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            check(helper, press.status() == Status.NEEDS_COAL, "3 are not enough, " + press.status());
            insert(helper, new ItemStack(Items.COAL, 1));
        }).thenIdle(3).thenExecute(() -> {
            check(helper, press.status() == Status.NO_GAS && press.energy().getEnergyStored() == 400_000, "1 mB is missing, " + press.status());
            check(helper, fill(helper, ModFluids.CARBON_DIOXIDE.get(), 1_000_000) == 64_001, "holds 128,000 mB");
        }).thenIdle(3).thenExecute(() -> {
            check(helper, press.status() == Status.WORKING, "should work, " + press.status());
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            MachineMenu menu = (MachineMenu) press.createMenu(1, player.getInventory(), player);
            check(helper, menu.gas() == 128_000 && menu.status() == Status.WORKING, "menu shows " + menu.gas());
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void pressSurvivesSavingAndBreaking(GameTestHelper helper) {
        DiamondPressBlockEntity press = press(helper, 400_000);
        fill(helper, ModFluids.CARBON_DIOXIDE.get(), 90_000);
        insert(helper, new ItemStack(Items.COAL, 5));
        helper.startSequence().thenIdle(10).thenExecute(() -> {
            var registries = helper.getLevel().registryAccess();
            var saved = press.saveWithoutMetadata(registries);
            DiamondPressBlockEntity copy = new DiamondPressBlockEntity(BlockPos.ZERO, press.getBlockState());
            copy.loadWithComponents(saved, registries);
            check(helper, copy.saveWithoutMetadata(registries).equals(saved) && saved.getInt("CarbonDioxide") == 90_000
                    && saved.getInt("Progress") > 0, "saved data changed: " + saved);
            helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
        }).thenIdle(2).thenExecute(() -> {
            helper.assertItemEntityCountIs(Items.COAL, POS, 3, 5);
            helper.assertItemEntityCountIs(ModBlocks.DIAMOND_PRESS.get().asItem(), POS, 3, 1);
        }).thenSucceed();
    }

    /** Products wait inside until there is room. */
    @GameTest(template = ROOM)
    public static void pressWaitsWhenFull(GameTestHelper helper) {
        DiamondPressBlockEntity press = press(helper, 400_000);
        for (int slot = MachineBlockEntity.INPUTS; slot < MachineBlockEntity.SLOTS; slot++) {
            press.items().setStackInSlot(slot, new ItemStack(Items.DIAMOND, 64));
        }
        fill(helper, ModFluids.CARBON_DIOXIDE.get(), 64_000);
        insert(helper, new ItemStack(Items.COAL, 4));
        helper.runAfterDelay(5, () -> {
            check(helper, press.status() == Status.OUTPUT_FULL && press.energy().getEnergyStored() == 400_000, "got " + press.status());
            helper.succeed();
        });
    }
}
