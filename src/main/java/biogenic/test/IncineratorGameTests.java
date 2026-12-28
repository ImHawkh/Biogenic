package biogenic.test;

import biogenic.Biogenic;
import biogenic.FuelValue;
import biogenic.InfoSource;
import biogenic.menu.IncineratorMenu;
import biogenic.multiblock.ControllerBlock;
import biogenic.multiblock.HollowPlantBlockEntity;
import biogenic.multiblock.IncineratorBlockEntity;
import biogenic.multiblock.PowerPlantBlockEntity;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModComponents;
import biogenic.registry.ModFluids;
import biogenic.storage.GasTankBlock;
import biogenic.storage.GasTankBlockEntity;
import biogenic.storage.StorageBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Incinerator, its fuels and the two kinds of gas. */
@GameTestHolder(Biogenic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IncineratorGameTests {
    private static final String ROOM = "test_room";
    private static final BlockPos CORNER = new BlockPos(3, 1, 5);
    private static final BlockPos CONTROLLER = CORNER.offset(1, 1, 0);
    private static final BlockPos INPUT = CORNER.offset(0, 1, 1);

    private static void check(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    /** Fuel goes in on the left, energy comes out on the right, carbon dioxide at the top. */
    private static void build(GameTestHelper helper, int width, int height, boolean gasPort) {
        BlockPos top = CORNER.offset(width - 1, height - 1, width - 1);
        for (BlockPos pos : BlockPos.betweenClosed(CORNER, top)) {
            boolean hollow = pos.getX() > CORNER.getX() && pos.getX() < top.getX() && pos.getY() > CORNER.getY()
                    && pos.getY() < top.getY() && pos.getZ() > CORNER.getZ() && pos.getZ() < top.getZ();
            helper.setBlock(pos, hollow ? Blocks.AIR : ModBlocks.PLANT_CASING.get());
        }
        helper.setBlock(INPUT, ModBlocks.ITEM_PORT.get());
        helper.setBlock(energyPort(width), ModBlocks.ENERGY_PORT.get());
        if (gasPort) {
            helper.setBlock(gasPort(height), ModBlocks.GAS_PORT.get());
        }
        helper.setBlock(CONTROLLER, ModBlocks.INCINERATOR_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
    }

    private static BlockPos energyPort(int width) {
        return CORNER.offset(width - 1, 1, 1);
    }

    private static BlockPos gasPort(int height) {
        return CORNER.offset(1, height - 1, 1);
    }

    private static IncineratorBlockEntity plant(GameTestHelper helper) {
        return helper.getBlockEntity(CONTROLLER);
    }

    private static int insert(GameTestHelper helper, ItemStack stack) {
        IItemHandler port = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(INPUT), Direction.WEST);
        return stack.getCount() - ItemHandlerHelper.insertItem(port, stack, false).getCount();
    }

    private static GasTankBlockEntity tank(GameTestHelper helper, BlockPos pos, Direction front) {
        helper.setBlock(pos, ModBlocks.GAS_TANK.get().defaultBlockState().setValue(StorageBlock.FACING, front));
        return helper.getBlockEntity(pos);
    }

    private static int fill(IFluidHandler handler, Fluid fluid, int amount) {
        return handler.fill(new FluidStack(fluid, amount), IFluidHandler.FluidAction.EXECUTE);
    }

    private static String info(InfoSource source) {
        List<String> lines = new ArrayList<>();
        source.addInfo(line -> lines.add(line.getString()));
        return String.join("\n", lines);
    }

    @GameTest(template = ROOM)
    public static void fuelValues(GameTestHelper helper) {
        for (var item : List.of(Items.OAK_LOG, Items.STRIPPED_BIRCH_WOOD, Items.LEATHER)) {
            check(helper, FuelValue.of(new ItemStack(item)) == 20_000, item + " should give 20000 FE");
        }
        check(helper, FuelValue.of(new ItemStack(Items.RED_WOOL)) == 10_000, "wool");
        check(helper, FuelValue.of(new ItemStack(Items.CHERRY_PLANKS)) == 5000, "planks");
        check(helper, FuelValue.of(new ItemStack(Items.STICK)) == 2500, "stick");
        for (var item : List.of(Items.COAL, Items.CHARCOAL, Items.COAL_BLOCK, Items.ROTTEN_FLESH, Items.LAVA_BUCKET)) {
            check(helper, FuelValue.of(new ItemStack(item)) == 0, item + " should not burn");
        }
        helper.succeed();
    }

    /** Only recipes made of fuel alone, string and rabbit hide do not burn by themselves. */
    @GameTest(template = ROOM)
    public static void craftingNeverCreatesFuel(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        int checked = 0;
        var level = helper.getLevel();
        for (RecipeHolder<CraftingRecipe> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            ItemStack result = holder.value().getResultItem(level.registryAccess());
            int out = FuelValue.of(result) * result.getCount();
            int in = 0;
            for (Ingredient ingredient : holder.value().getIngredients()) {
                int cheapest = Integer.MAX_VALUE;
                for (ItemStack option : ingredient.getItems()) {
                    cheapest = Math.min(cheapest, FuelValue.of(option));
                }
                in += cheapest == Integer.MAX_VALUE ? 0 : cheapest;
            }
            if (in > 0 && out > 0) {
                checked++;
                if (out > in) {
                    problems.add(holder.id() + " " + in + " -> " + out);
                }
            }
        }
        check(helper, checked > 20 && problems.isEmpty(), checked + " recipes, these create energy: " + problems);
        helper.succeed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void smallestIncinerator(GameTestHelper helper) {
        build(helper, 3, 3, true);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            check(helper, plant(helper).isFormed(), "should be complete");
            check(helper, plant(helper).status() == IncineratorBlockEntity.Status.NO_FUEL, "starts without fuel");
            check(helper, insert(helper, new ItemStack(Items.COAL)) == 0, "coal should stay out");
            check(helper, insert(helper, new ItemStack(Items.OAK_LOG, 2)) == 2, "logs should fit");
        }).thenIdle(10).thenExecute(() -> {
            check(helper, plant(helper).energyPerTick() == 1000, "1000 FE per tick, got " + plant(helper).energyPerTick());
            check(helper, plant(helper).trashCount() == 1, "only the first log burns yet");
            check(helper, plant(helper).getBlockState().getValue(ControllerBlock.LIT), "should be lit");
        }).thenIdle(45).thenExecute(() -> {
            check(helper, plant(helper).energy() == 40_000, "2 logs give 40000 FE, got " + plant(helper).energy());
            check(helper, plant(helper).carbonDioxide().getFluidAmount() == 2000, "and 2000 mB");
            check(helper, plant(helper).status() == IncineratorBlockEntity.Status.NO_FUEL, "burned out");
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void biggestIncineratorIsTenTimesAsFast(GameTestHelper helper) {
        build(helper, 7, 10, true);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            check(helper, plant(helper).volume() == HollowPlantBlockEntity.MAX_VOLUME, "volume " + plant(helper).volume());
            ItemHandlerHelper.insertItemStacked(plant(helper).trash(), new ItemStack(Items.STICK, 64), false);
            ItemHandlerHelper.insertItemStacked(plant(helper).trash(), new ItemStack(Items.OAK_LOG, 64), false);
        }).thenIdle(3).thenExecute(() -> check(helper, plant(helper).energyPerTick() == 10_000,
                "10000 FE per tick, got " + plant(helper).energyPerTick())).thenSucceed();
    }

    /** Works without a gas port. What does not fit is lost, the energy is not. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void excessCarbonDioxideEscapes(GameTestHelper helper) {
        build(helper, 3, 3, false);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            check(helper, plant(helper).isFormed(), "should be complete without a gas port");
            var gas = plant(helper).carbonDioxide();
            fill(gas, ModFluids.CARBON_DIOXIDE.get(), gas.getCapacity() - 100);
            check(helper, fill(gas, ModFluids.BIOGAS.get(), 10) == 0, "biogas does not belong here");
            insert(helper, new ItemStack(Items.OAK_LOG, 1));
        }).thenIdle(40).thenExecute(() -> {
            check(helper, plant(helper).energy() == 20_000, "all the energy, got " + plant(helper).energy());
            check(helper, plant(helper).carbonDioxide().getSpace() == 0, "tank should be full");
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void waitsWhileEnergyIsFull(GameTestHelper helper) {
        build(helper, 3, 3, true);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            CompoundTag tag = plant(helper).saveWithoutMetadata(helper.getLevel().registryAccess());
            tag.putInt("Energy", 499_500);
            plant(helper).loadWithComponents(tag, helper.getLevel().registryAccess());
            insert(helper, new ItemStack(Items.OAK_LOG, 3));
        }).thenIdle(20).thenExecute(() -> {
            check(helper, plant(helper).energy() == 500_000, "never more than fits, got " + plant(helper).energy());
            check(helper, plant(helper).status() == IncineratorBlockEntity.Status.ENERGY_FULL, "should wait");
            check(helper, plant(helper).trashCount() == 2, "no fuel is wasted, left " + plant(helper).trashCount());
            IEnergyStorage port = helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK,
                    helper.absolutePos(energyPort(3)), Direction.EAST);
            check(helper, port.receiveEnergy(100, false) == 0, "ports only give");
            check(helper, port.extractEnergy(5000, false) == 5000, "energy should come out");
        }).thenIdle(20).thenExecute(() -> check(helper, plant(helper).energy() == 500_000, "should go on")).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void portsHandEverythingOn(GameTestHelper helper) {
        build(helper, 3, 3, true);
        BlockPos sink = energyPort(3).east(2);
        helper.setBlock(energyPort(3).east(), ModBlocks.POWER_CABLE.get());
        helper.setBlock(sink, Blocks.TARGET);
        BlockPos pipe = gasPort(3).above();
        helper.setBlock(pipe, ModBlocks.GAS_PIPE.get());
        GasTankBlockEntity tank = tank(helper, pipe.above(), Direction.NORTH);
        helper.startSequence().thenIdle(5).thenExecute(() -> insert(helper, new ItemStack(Items.WHITE_WOOL, 4)))
                .thenIdle(25).thenExecute(() -> {
                    check(helper, info(helper.getBlockEntity(pipe)).startsWith("Contains Carbon Dioxide\nFlow: "), info(helper.getBlockEntity(pipe)));
                    check(helper, info(plant(helper)).startsWith("Producing 1,000 FE/t of 1,000 FE/t"), info(plant(helper)));
                    check(helper, info(plant(helper)).contains("Fuel: 1 / 64\n  1 x White Wool"), info(plant(helper)));
                }).thenIdle(40).thenExecute(() -> {
                    int energy = TestEnergySink.at(helper.absolutePos(sink)).getEnergyStored();
                    check(helper, energy == 40_000, "4 wool give 40000 FE, got " + energy);
                    check(helper, tank.amount() == 2000, "and 2000 mB, got " + tank.amount());
                    check(helper, info(tank).equals("Carbon Dioxide: 2,000 / 640,000 mB"), info(tank));
                    check(helper, tank.getBlockState().getValue(GasTankBlock.CARBON_DIOXIDE), "should show the other color");
                }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void gasesNeverMix(GameTestHelper helper) {
        BlockPos pipe = new BlockPos(5, 1, 5);
        helper.setBlock(pipe, ModBlocks.GAS_PIPE.get());
        GasTankBlockEntity left = tank(helper, pipe.west(), Direction.NORTH);
        GasTankBlockEntity right = tank(helper, pipe.east(), Direction.NORTH);
        Fluid biogas = ModFluids.BIOGAS.get();
        Fluid carbonDioxide = ModFluids.CARBON_DIOXIDE.get();
        IFluidHandler back = left.handler(Direction.SOUTH);
        IFluidHandler front = left.handler(Direction.NORTH);
        check(helper, back.fill(new FluidStack(carbonDioxide, 5), IFluidHandler.FluidAction.SIMULATE) == 5, "takes anything while empty");
        check(helper, fill(back, biogas, 100) == 100 && front.getFluidInTank(0).is(biogas), "a simulation must not decide the kind");
        check(helper, fill(back, carbonDioxide, 100) == 0, "biogas tank takes no carbon dioxide");
        check(helper, front.drain(new FluidStack(carbonDioxide, 50), IFluidHandler.FluidAction.EXECUTE).isEmpty(), "and gives none");
        fill(right.handler(Direction.SOUTH), carbonDioxide, 100);
        IFluidHandler input = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(pipe), Direction.UP);
        check(helper, fill(input, biogas, 60) == 60 && fill(input, carbonDioxide, 80) == 80, "both gases share the pipe");
        check(helper, left.amount() == 160 && right.amount() == 180, left.amount() + " and " + right.amount());
        check(helper, front.drain(160, IFluidHandler.FluidAction.EXECUTE).is(biogas) && fill(back, carbonDioxide, 10) == 10,
                "an emptied tank can be used for the other gas");
        // The flow is measured over a second.
        fill(right.handler(Direction.SOUTH), carbonDioxide, 10);
        helper.onEachTick(() -> fill(input, carbonDioxide, 10));
        GasTankBlockEntity third = tank(helper, pipe.south(), Direction.SOUTH);
        fill(third.handler(Direction.NORTH), biogas, 10);
        helper.onEachTick(() -> fill(input, biogas, 10));
        helper.runAfterDelay(25, () -> {
            String text = info(helper.getBlockEntity(pipe));
            check(helper, text.startsWith("Contains Biogas\nContains Carbon Dioxide\n"), text);
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void powerPlantTakesNoCarbonDioxide(GameTestHelper helper) {
        PowerPlantBlockEntity plant = new PowerPlantBlockEntity(BlockPos.ZERO, ModBlocks.POWER_PLANT_CONTROLLER.get().defaultBlockState());
        check(helper, fill(plant.gas(), ModFluids.CARBON_DIOXIDE.get(), 10) == 0, "carbon dioxide does not burn");
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void brokenTankRemembersItsGas(GameTestHelper helper) {
        BlockPos pos = new BlockPos(5, 1, 5);
        GasTankBlockEntity tank = tank(helper, pos, Direction.NORTH);
        fill(tank.handler(Direction.SOUTH), ModFluids.CARBON_DIOXIDE.get(), 1234);
        ItemStack item = Block.getDrops(tank.getBlockState(), helper.getLevel(), helper.absolutePos(pos), tank).getFirst();
        check(helper, item.getOrDefault(ModComponents.CARBON_DIOXIDE.get(), 0) == 1234 && !item.has(ModComponents.GAS.get()),
                "wrong contents: " + item.getComponentsPatch());
        List<Component> lines = new ArrayList<>();
        item.getItem().appendHoverText(item, net.minecraft.world.item.Item.TooltipContext.EMPTY, lines, net.minecraft.world.item.TooltipFlag.NORMAL);
        check(helper, lines.getFirst().getString().equals("Carbon Dioxide: 1,234 / 640,000 mB"), lines.toString());
        GasTankBlockEntity placed = tank(helper, pos.east(3), Direction.NORTH);
        placed.applyComponentsFromItemStack(item);
        check(helper, placed.handler(null).getFluidInTank(0).is(ModFluids.CARBON_DIOXIDE.get()) && placed.amount() == 1234, "kind lost");
        var registries = helper.getLevel().registryAccess();
        GasTankBlockEntity copy = new GasTankBlockEntity(BlockPos.ZERO, placed.getBlockState());
        copy.loadWithComponents(placed.saveWithoutMetadata(registries), registries);
        check(helper, copy.handler(null).getFluidInTank(0).is(ModFluids.CARBON_DIOXIDE.get()), "kind lost by saving");
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void incineratorSurvivesSaving(GameTestHelper helper) {
        build(helper, 3, 3, true);
        helper.startSequence().thenIdle(5).thenExecute(() -> insert(helper, new ItemStack(Items.OAK_LOG, 5))).thenIdle(10)
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = plant(helper).saveWithoutMetadata(registries);
                    IncineratorBlockEntity copy = new IncineratorBlockEntity(BlockPos.ZERO, plant(helper).getBlockState());
                    copy.loadWithComponents(saved, registries);
                    check(helper, copy.saveWithoutMetadata(registries).equals(saved), "saved data changed: " + saved);
                    // Nothing is lost: burned, burning and waiting fuel together are still 5 logs.
                    check(helper, saved.getInt("Energy") + saved.getInt("Fuel") + 20_000 * copy.trashCount() == 100_000, "energy lost: " + saved);
                    check(helper, copy.carbonDioxide().getFluidAmount() == saved.getInt("Energy") / 20, "gas lost");
                    helper.setBlock(CONTROLLER, Blocks.AIR);
                }).thenIdle(2).thenExecute(() -> helper.assertItemEntityCountIs(Items.OAK_LOG, CONTROLLER, 4, 4)).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void hintsForTheIncinerator(GameTestHelper helper) {
        build(helper, 3, 3, true);
        helper.setBlock(energyPort(3), ModBlocks.PLANT_CASING.get());
        helper.startSequence().thenIdle(3).thenExecute(() -> check(helper, info(plant(helper)).equals("Needs an Energy Port"), info(plant(helper))))
                .thenExecute(() -> helper.setBlock(energyPort(3), ModBlocks.FLYWHEEL.get())).thenIdle(3)
                .thenExecute(() -> check(helper, info(plant(helper)).equals("Flywheel does not belong here"), info(plant(helper)))).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void shiftClickSortsFuel(GameTestHelper helper) {
        build(helper, 5, 6, true);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            player.getInventory().setItem(0, new ItemStack(Items.OAK_PLANKS, 10));
            player.getInventory().setItem(1, new ItemStack(Items.COAL, 10));
            IncineratorMenu menu = (IncineratorMenu) plant(helper).createMenu(1, player.getInventory(), player);
            int hotbar = menu.slots.size() - 9;
            menu.quickMoveStack(player, hotbar);
            menu.quickMoveStack(player, hotbar + 1);
            check(helper, plant(helper).trashCount() == 10, "planks should move in, got " + plant(helper).trashCount());
            check(helper, player.getInventory().countItem(Items.COAL) == 10, "coal should stay with the player");
            check(helper, menu.clickMenuButton(player, IncineratorMenu.BUTTON_SCROLL + 1) && menu.firstRow() == 1, "should scroll");
            check(helper, !menu.clickMenuButton(player, 0) && !menu.clickMenuButton(player, -5), "unknown buttons do nothing");
        }).thenSucceed();
    }

    private IncineratorGameTests() {
    }
}
