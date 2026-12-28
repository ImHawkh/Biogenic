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
import biogenic.storage.BatteryBlockEntity;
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
import net.minecraft.world.inventory.ClickType;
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

    /** Fuel goes in on the left, energy on the right, carbon dioxide comes out at the top. */
    private static void build(GameTestHelper helper, int width, int height) {
        BlockPos top = CORNER.offset(width - 1, height - 1, width - 1);
        for (BlockPos pos : BlockPos.betweenClosed(CORNER, top)) {
            boolean hollow = pos.getX() > CORNER.getX() && pos.getX() < top.getX() && pos.getY() > CORNER.getY()
                    && pos.getY() < top.getY() && pos.getZ() > CORNER.getZ() && pos.getZ() < top.getZ();
            helper.setBlock(pos, hollow ? Blocks.AIR : ModBlocks.PLANT_CASING.get());
        }
        helper.setBlock(INPUT, ModBlocks.ITEM_PORT.get());
        helper.setBlock(energyPort(width), ModBlocks.ENERGY_PORT.get());
        helper.setBlock(gasPort(height), ModBlocks.GAS_PORT.get());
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

    private static void charge(GameTestHelper helper, int energy) {
        CompoundTag tag = plant(helper).saveWithoutMetadata(helper.getLevel().registryAccess());
        tag.putInt("Energy", energy);
        plant(helper).loadWithComponents(tag, helper.getLevel().registryAccess());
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
        for (var item : List.of(Items.OAK_LOG, Items.STRIPPED_BIRCH_WOOD, Items.LEATHER, Items.COAL, Items.CHARCOAL)) {
            check(helper, FuelValue.of(new ItemStack(item)) == 2000, item + " should give 2000 mB");
        }
        check(helper, FuelValue.of(new ItemStack(Items.RED_WOOL)) == 1000, "wool");
        check(helper, FuelValue.of(new ItemStack(Items.CHERRY_PLANKS)) == 500, "planks");
        check(helper, FuelValue.of(new ItemStack(Items.STICK)) == 250, "stick");
        for (var item : List.of(Items.COAL_BLOCK, Items.ROTTEN_FLESH, Items.LAVA_BUCKET)) {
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
        check(helper, checked > 20 && problems.isEmpty(), checked + " recipes, these create carbon dioxide: " + problems);
        helper.succeed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void smallestIncinerator(GameTestHelper helper) {
        build(helper, 3, 3);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            check(helper, plant(helper).isFormed(), "should be complete");
            check(helper, plant(helper).status() == IncineratorBlockEntity.Status.NO_FUEL, "starts without fuel");
            charge(helper, 100_000);
            check(helper, insert(helper, new ItemStack(Items.ROTTEN_FLESH)) == 0, "flesh should stay out");
            check(helper, insert(helper, new ItemStack(Items.WHITE_WOOL, 2)) == 2, "wool should fit");
        }).thenIdle(10).thenExecute(() -> {
            check(helper, plant(helper).gasPerTick() == 50, "50 mB per tick, got " + plant(helper).gasPerTick());
            check(helper, plant(helper).trashCount() == 1, "only the first wool burns yet");
            check(helper, plant(helper).getBlockState().getValue(ControllerBlock.LIT), "should be lit");
        }).thenIdle(45).thenExecute(() -> {
            check(helper, plant(helper).carbonDioxide().getFluidAmount() == 2000, "2 wool give 2000 mB");
            check(helper, plant(helper).energy() == 80_000, "and use 20000 FE, left " + plant(helper).energy());
            check(helper, plant(helper).status() == IncineratorBlockEntity.Status.NO_FUEL, "burned out");
        }).thenSucceed();
    }

    /** 1, 8 and 200 hollow blocks. */
    @GameTest(template = ROOM)
    public static void biggerIncineratorIsFaster(GameTestHelper helper) {
        for (int volume = 2; volume <= HollowPlantBlockEntity.MAX_VOLUME; volume++) {
            check(helper, IncineratorBlockEntity.maxGasPerTick(volume) > IncineratorBlockEntity.maxGasPerTick(volume - 1), "no gain at " + volume);
        }
        check(helper, IncineratorBlockEntity.maxGasPerTick(1) == 50 && IncineratorBlockEntity.maxGasPerTick(8) == 85, "wrong speed");
        build(helper, 7, 10);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            check(helper, plant(helper).volume() == HollowPlantBlockEntity.MAX_VOLUME, "volume " + plant(helper).volume());
            charge(helper, 1_000_000);
            ItemHandlerHelper.insertItemStacked(plant(helper).trash(), new ItemStack(Items.STICK, 64), false);
            ItemHandlerHelper.insertItemStacked(plant(helper).trash(), new ItemStack(Items.WHITE_WOOL, 64), false);
        }).thenIdle(3).thenExecute(() -> check(helper, plant(helper).gasPerTick() == 1045,
                "1045 mB per tick, got " + plant(helper).gasPerTick())).thenSucceed();
    }

    /** A log gives 2000 mB in the smallest and never more than 3000, so a rough diamond takes 8 to 16 logs. */
    @GameTest(template = ROOM)
    public static void bigIncineratorsGetMoreOutOfALog(GameTestHelper helper) {
        int before = 0;
        for (int volume = 1; volume <= HollowPlantBlockEntity.MAX_VOLUME; volume++) {
            int gas = IncineratorBlockEntity.gasOf(2000, volume);
            check(helper, gas >= Math.max(before, 2000) && gas <= 3000 && (gas == 3000) == (volume >= 27), gas + " mB at " + volume);
            before = gas;
        }
        check(helper, IncineratorBlockEntity.gasOf(2000, 1) == 2000, "no bonus for the smallest");
        build(helper, 7, 10);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            charge(helper, 1_000_000);
            insert(helper, new ItemStack(Items.OAK_LOG, 2));
        }).thenIdle(20).thenExecute(() -> {
            int gas = plant(helper).carbonDioxide().getFluidAmount();
            check(helper, gas == 6000 && plant(helper).energy() == 940_000, gas + " mB, " + plant(helper).energy() + " FE left");
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void waitsWhileGasIsFull(GameTestHelper helper) {
        build(helper, 3, 3);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            charge(helper, 100_000);
            var gas = plant(helper).carbonDioxide();
            fill(gas, ModFluids.CARBON_DIOXIDE.get(), gas.getCapacity() - 120);
            check(helper, fill(gas, ModFluids.BIOGAS.get(), 10) == 0, "biogas does not belong here");
            insert(helper, new ItemStack(Items.WHITE_WOOL, 2));
        }).thenIdle(20).thenExecute(() -> {
            check(helper, plant(helper).status() == IncineratorBlockEntity.Status.GAS_FULL, "should wait, " + plant(helper).status());
            check(helper, plant(helper).carbonDioxide().getSpace() == 0 && plant(helper).energy() == 98_800, "used " + plant(helper).energy());
            check(helper, plant(helper).trashCount() == 1, "no fuel is wasted");
            plant(helper).carbonDioxide().drain(5000, IFluidHandler.FluidAction.EXECUTE);
        }).thenIdle(50).thenExecute(() -> {
            check(helper, plant(helper).carbonDioxide().getSpace() == 5000 - 1880, "the rest comes later, " + plant(helper).carbonDioxide().getSpace());
            check(helper, plant(helper).energy() == 80_000, "used " + plant(helper).energy());
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void waitsWithoutEnergy(GameTestHelper helper) {
        build(helper, 3, 3);
        helper.startSequence().thenIdle(5).thenExecute(() -> insert(helper, new ItemStack(Items.WHITE_WOOL, 3))).thenIdle(10).thenExecute(() -> {
            check(helper, plant(helper).status() == IncineratorBlockEntity.Status.NO_ENERGY, "should wait, " + plant(helper).status());
            check(helper, plant(helper).trashCount() == 3 && plant(helper).carbonDioxide().isEmpty(), "nothing burns");
            IEnergyStorage port = helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK,
                    helper.absolutePos(energyPort(3)), Direction.EAST);
            check(helper, port.canReceive() && !port.canExtract(), "ports only take");
            check(helper, port.receiveEnergy(50_000, true) == 20_000 && port.receiveEnergy(50_000, false) == 20_000, "as much as the port moves");
            check(helper, port.receiveEnergy(1, false) == 0, "not twice in a tick");
            check(helper, port.extractEnergy(5000, false) == 0 && plant(helper).energy() == 20_000, "gives nothing back");
        }).thenIdle(50).thenExecute(() -> {
            check(helper, plant(helper).carbonDioxide().getFluidAmount() == 2000 && plant(helper).energy() == 0, "enough for 2 wool");
            check(helper, plant(helper).trashCount() == 1 && plant(helper).status() == IncineratorBlockEntity.Status.NO_ENERGY, "waits again");
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void portsHandEverythingOn(GameTestHelper helper) {
        build(helper, 3, 3);
        BlockPos source = energyPort(3).east(2);
        helper.setBlock(energyPort(3).east(), ModBlocks.POWER_CABLE.get());
        helper.setBlock(source, ModBlocks.BATTERY.get().defaultBlockState().setValue(StorageBlock.FACING, Direction.WEST));
        BatteryBlockEntity battery = helper.getBlockEntity(source);
        battery.insert(1_000_000, false);
        BlockPos pipe = gasPort(3).above();
        helper.setBlock(pipe, ModBlocks.GAS_PIPE.get());
        GasTankBlockEntity tank = tank(helper, pipe.above(), Direction.NORTH);
        helper.startSequence().thenIdle(5).thenExecute(() -> insert(helper, new ItemStack(Items.OAK_PLANKS, 4)))
                .thenIdle(25).thenExecute(() -> {
                    check(helper, info(helper.getBlockEntity(pipe)).startsWith("Contains Carbon Dioxide\nFlow: "), info(helper.getBlockEntity(pipe)));
                    check(helper, info(plant(helper)).startsWith("Producing 1,000 mB/s of 1,000 mB/s\nUsing 500 FE/t"), info(plant(helper)));
                    check(helper, info(plant(helper)).contains("Fuel: 1 / 64\n  1 x Oak Planks"), info(plant(helper)));
                }).thenIdle(40).thenExecute(() -> {
                    int left = battery.amount() + plant(helper).energy();
                    check(helper, left == 980_000, "4 planks use 20000 FE, left " + left);
                    check(helper, tank.amount() == 2000, "and give 2000 mB, got " + tank.amount());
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
        build(helper, 3, 3);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            charge(helper, 100_000);
            insert(helper, new ItemStack(Items.WHITE_WOOL, 5));
        }).thenIdle(10)
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag saved = plant(helper).saveWithoutMetadata(registries);
                    IncineratorBlockEntity copy = new IncineratorBlockEntity(BlockPos.ZERO, plant(helper).getBlockState());
                    copy.loadWithComponents(saved, registries);
                    check(helper, copy.saveWithoutMetadata(registries).equals(saved), "saved data changed: " + saved);
                    // Nothing is lost: burned, burning and waiting fuel together are still 5 wool.
                    check(helper, copy.carbonDioxide().getFluidAmount() + saved.getInt("Burning") + 1000 * copy.trashCount() == 5000, "fuel lost: " + saved);
                    check(helper, copy.carbonDioxide().getFluidAmount() == (100_000 - saved.getInt("Energy")) / 10, "energy lost");
                    helper.setBlock(CONTROLLER, Blocks.AIR);
                }).thenIdle(2).thenExecute(() -> helper.assertItemEntityCountIs(Items.WHITE_WOOL, CONTROLLER, 4, 4)).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void hintsForTheIncinerator(GameTestHelper helper) {
        build(helper, 3, 3);
        helper.setBlock(energyPort(3), ModBlocks.PLANT_CASING.get());
        helper.startSequence().thenIdle(3).thenExecute(() -> check(helper, info(plant(helper)).equals("Needs an Energy Port"), info(plant(helper))))
                .thenExecute(() -> helper.setBlock(energyPort(3), ModBlocks.FLYWHEEL.get())).thenIdle(3)
                .thenExecute(() -> check(helper, info(plant(helper)).equals("Flywheel does not belong here"), info(plant(helper))))
                .thenExecute(() -> {
                    helper.setBlock(energyPort(3), ModBlocks.ENERGY_PORT.get());
                    helper.setBlock(gasPort(3), ModBlocks.PLANT_CASING.get());
                }).thenIdle(3)
                .thenExecute(() -> check(helper, info(plant(helper)).equals("Needs a Gas Port"), info(plant(helper)))).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void shiftClickSortsFuel(GameTestHelper helper) {
        build(helper, 5, 6);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            player.getInventory().setItem(0, new ItemStack(Items.OAK_PLANKS, 10));
            player.getInventory().setItem(1, new ItemStack(Items.ROTTEN_FLESH, 10));
            player.getInventory().setItem(2, new ItemStack(Items.COAL, 10));
            IncineratorMenu menu = (IncineratorMenu) plant(helper).createMenu(1, player.getInventory(), player);
            int hotbar = menu.slots.size() - 9;
            menu.quickMoveStack(player, hotbar);
            menu.quickMoveStack(player, hotbar + 1);
            menu.clicked(hotbar + 2, 0, ClickType.PICKUP, player);
            menu.clicked(1, 0, ClickType.PICKUP, player);
            check(helper, menu.getCarried().isEmpty(), "coal should go in by hand");
            check(helper, plant(helper).trashCount() == 20, "planks and coal should move in, got " + plant(helper).trashCount());
            check(helper, player.getInventory().countItem(Items.ROTTEN_FLESH) == 10, "flesh should stay with the player");
            check(helper, menu.clickMenuButton(player, IncineratorMenu.BUTTON_SCROLL + 1) && menu.firstRow() == 1, "should scroll");
            check(helper, !menu.clickMenuButton(player, 0) && !menu.clickMenuButton(player, -5), "unknown buttons do nothing");
        }).thenSucceed();
    }

    private IncineratorGameTests() {
    }
}
