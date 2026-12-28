package biogenic.test;

import biogenic.Biogenic;
import biogenic.InfoSource;
import biogenic.multiblock.ControllerBlock;
import biogenic.multiblock.DigesterBlockEntity;
import biogenic.multiblock.ItemPortBlock;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModComponents;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.machine.GasMachineBlockEntity;
import biogenic.machine.MachineBlock;
import biogenic.machine.MachineBlockEntity;
import biogenic.machine.Metal;
import biogenic.machine.MetalBlockEntity;
import biogenic.machine.MetalValue;
import biogenic.machine.ShredderBlockEntity;
import biogenic.storage.BatteryBlockEntity;
import biogenic.storage.GasTankBlockEntity;
import biogenic.storage.StorageBlock;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Shredder, gas tank, battery and advancements. */
@GameTestHolder(Biogenic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MachineGameTests {
    private static final String ROOM = "test_room";
    private static final BlockPos POS = new BlockPos(5, 1, 5);

    static void check(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    private static ShredderBlockEntity shredder(GameTestHelper helper, int energy) {
        return (ShredderBlockEntity) machine(helper, POS, ModBlocks.SHREDDER.get(), energy);
    }

    static MachineBlockEntity machine(GameTestHelper helper, BlockPos pos, Block block, int energy) {
        helper.setBlock(pos, block.defaultBlockState().setValue(MachineBlock.FACING, Direction.EAST));
        MachineBlockEntity machine = helper.getBlockEntity(pos);
        machine.energy().receiveEnergy(energy, false);
        return machine;
    }

    private static ItemStack damaged(Item item, int left) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() - left);
        return stack;
    }

    static IItemHandler items(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), side);
    }

    static IFluidHandler gas(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(pos), side);
    }

    private static IEnergyStorage energy(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, helper.absolutePos(pos), side);
    }

    private static FluidStack biogas(int amount) {
        return new FluidStack(ModFluids.BIOGAS.get(), amount);
    }

    private static int insert(GameTestHelper helper, Item item, int count) {
        return count - ItemHandlerHelper.insertItemStacked(items(helper, POS, Direction.WEST), new ItemStack(item, count), false).getCount();
    }

    static int count(GameTestHelper helper, BlockPos pos, Item item) {
        return helper.<BarrelBlockEntity>getBlockEntity(pos).countItem(item);
    }

    static String info(BlockEntity source) {
        List<String> lines = new ArrayList<>();
        ((InfoSource) source).addInfo(line -> lines.add(line.getString()));
        return String.join("; ", lines);
    }

    // --- Shredder ---

    @GameTest(template = ROOM, timeoutTicks = 400)
    public static void shredderKeepsTheExactValue(GameTestHelper helper) {
        ShredderBlockEntity shredder = shredder(helper, 400_000);
        helper.setBlock(POS.east(), Blocks.BARREL);
        helper.setBlock(POS.west(), Blocks.BARREL);
        insert(helper, Items.ROTTEN_FLESH, 4);
        insert(helper, Items.OAK_LEAVES, 6);
        helper.startSequence().thenIdle(215).thenExecute(() -> {
            // 4 flesh make 4, 4 leaves make 1. Two leaves are half of another one.
            check(helper, count(helper, POS.east(), ModItems.SHREDDED_WASTE.get()) == 5, "expected 5, got "
                    + count(helper, POS.east(), ModItems.SHREDDED_WASTE.get()));
            check(helper, shredder.energy().getEnergyStored() == 300_000, "20,000 FE each, left " + shredder.energy().getEnergyStored());
            check(helper, shredder.status() == ShredderBlockEntity.Status.IDLE, "should wait for more, but is " + shredder.status());
            check(helper, count(helper, POS.west(), ModItems.SHREDDED_WASTE.get()) == 0, "waste only leaves at the front");
            insert(helper, Items.OAK_LEAVES, 2);
        }).thenIdle(50).thenExecute(() ->
                check(helper, count(helper, POS.east(), ModItems.SHREDDED_WASTE.get()) == 6, "the half has to be kept")
        ).thenSucceed();
    }

    static void upgrade(GameTestHelper helper, Player player, Item item) {
        upgrade(helper, player, item, POS);
    }

    private static void upgrade(GameTestHelper helper, Player player, Item item, BlockPos pos) {
        ItemStack stack = new ItemStack(item, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos target = helper.absolutePos(pos);
        item.onItemUseFirst(stack, new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
    }

    /** The energy used in the same time shows the speed, as the energy for each piece of work never changes. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void upgradesSpeedUpEveryMachine(GameTestHelper helper) {
        var blocks = java.util.List.of(ModBlocks.SHREDDER.get(), ModBlocks.DISMANTLER.get(), ModBlocks.METAL_RECYCLER.get(),
                ModBlocks.DIAMOND_PRESS.get(), ModBlocks.GROWTH_CHAMBER.get());
        var inputs = java.util.List.of(Items.ROTTEN_FLESH, Items.IRON_SHOVEL, Items.IRON_SHOVEL, Items.COAL, ModItems.ROUGH_DIAMOND.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        int[][] left = new int[4][blocks.size()];
        for (int i = 0; i < blocks.size(); i++) {
            BlockPos pos = new BlockPos(2, 1, 1 + 2 * i);
            MachineBlockEntity machine = machine(helper, pos, blocks.get(i), 400_000);
            for (int n = 0; n < 8; n++) {
                net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(items(helper, pos, Direction.UP), new ItemStack(inputs.get(i)), false);
            }
            if (machine instanceof GasMachineBlockEntity gasMachine) {
                gasMachine.gasInput().fill(new net.neoforged.neoforge.fluids.FluidStack(gasMachine.fluid(), 64_000),
                        net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            }
        }
        var sequence = helper.startSequence().thenIdle(3);
        for (int step = 0; step <= 3; step++) {
            int tier = step;
            sequence = sequence.thenExecute(() -> {
                for (int i = 0; i < blocks.size(); i++) {
                    BlockPos pos = new BlockPos(2, 1, 1 + 2 * i);
                    MachineBlockEntity machine = helper.getBlockEntity(pos);
                    left[tier][i] = machine.energy().getEnergyStored();
                    if (tier == 1 || tier == 2) {
                        upgrade(helper, player, tier == 1 ? ModItems.ADVANCED_UPGRADE.get() : ModItems.ELITE_UPGRADE.get(), pos);
                        check(helper, info(machine).contains("Speed: " + (tier + 1) + "x"), info(machine));
                    }
                }
            }).thenIdle(30);
        }
        sequence.thenExecute(() -> {
            for (int i = 0; i < blocks.size(); i++) {
                double basic = left[0][i] - left[1][i];
                double advanced = (left[1][i] - left[2][i]) / basic;
                double elite = (left[2][i] - left[3][i]) / basic;
                check(helper, basic > 0 && Math.abs(advanced - 2) < 0.15 && Math.abs(elite - 3) < 0.2,
                        blocks.get(i) + ": " + basic + " FE, advanced " + advanced + ", elite " + elite);
            }
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 500)
    public static void shredderUpgradesDoubleAndTripleTheSpeed(GameTestHelper helper) {
        ShredderBlockEntity shredder = shredder(helper, 400_000);
        helper.setBlock(POS.east(), Blocks.BARREL);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Item advanced = ModItems.ADVANCED_UPGRADE.get();
        Item elite = ModItems.ELITE_UPGRADE.get();
        upgrade(helper, player, elite);
        helper.assertBlockProperty(POS, MachineBlock.TIER, biogenic.Tier.BASIC);
        check(helper, player.getMainHandItem().getCount() == 2, "an upgrade that does not fit is kept");
        insert(helper, Items.ROTTEN_FLESH, 64);
        // 130 ticks each, with some room for handing the waste over.
        helper.startSequence().thenIdle(130).thenExecute(() -> {
            check(helper, count(helper, POS.east(), ModItems.SHREDDED_WASTE.get()) == 3, "basic makes 3, got " + count(helper, POS.east(), ModItems.SHREDDED_WASTE.get()));
            upgrade(helper, player, advanced);
            upgrade(helper, player, advanced);
            check(helper, player.getMainHandItem().getCount() == 2, "the same upgrade does not fit twice");
            helper.assertBlockProperty(POS, MachineBlock.TIER, biogenic.Tier.ADVANCED);
            check(helper, helper.getBlockEntity(POS) == shredder && info(shredder).contains("Speed: 2x"), info(shredder));
        }).thenIdle(130).thenExecute(() -> {
            int made = count(helper, POS.east(), ModItems.SHREDDED_WASTE.get());
            check(helper, made == 9, "advanced makes 6 more, got " + made);
            upgrade(helper, player, elite);
            check(helper, player.getMainHandItem().getCount() == 1, "a built in upgrade is used up");
            helper.assertBlockProperty(POS, MachineBlock.TIER, biogenic.Tier.ELITE);
        }).thenIdle(130).thenExecute(() -> {
            int made = count(helper, POS.east(), ModItems.SHREDDED_WASTE.get());
            check(helper, made == 19, "elite makes 10 more, got " + made);
            // 130 + 2 * 130 + 3 * 130 steps for 500 FE each.
            int used = 400_000 - shredder.energy().getEnergyStored();
            check(helper, Math.abs(used - 390_000) <= 3_000, "speed must not change the energy for each waste, used " + used);
            helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
        }).thenIdle(2).thenExecute(() -> {
            helper.assertItemEntityCountIs(ModBlocks.SHREDDER.get().asItem(), POS, 3, 1);
            helper.assertItemEntityCountIs(advanced, POS, 3, 1);
            helper.assertItemEntityCountIs(elite, POS, 3, 1);
        }).thenSucceed();
    }

    // --- Dismantler and recycler ---

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void dismantlerGivesEverythingBack(GameTestHelper helper) {
        MachineBlockEntity machine = machine(helper, POS, ModBlocks.DISMANTLER.get(), 400_000);
        helper.setBlock(POS.east(), Blocks.BARREL);
        check(helper, insert(helper, ModItems.SCRAPS.get(Metal.IRON).get(), 1) == 0, "scrap can not be taken apart again");
        check(helper, insert(helper, Items.DIAMOND_SWORD, 1) == 0 && insert(helper, Items.ROTTEN_FLESH, 1) == 0, "only metal");
        insert(helper, Items.IRON_CHESTPLATE, 1);
        insert(helper, Items.GOLDEN_SWORD, 1);
        // Together 5 ingots, one of them alone is no whole number.
        int max = new ItemStack(Items.IRON_HELMET).getMaxDamage();
        machine.items().setStackInSlot(4, damaged(Items.IRON_HELMET, 50));
        machine.items().setStackInSlot(5, damaged(Items.IRON_HELMET, max - 50));
        helper.startSequence().thenIdle(175).thenExecute(() -> {
            int iron = count(helper, POS.east(), ModItems.SCRAPS.get(Metal.IRON).get());
            // Rounding may keep a thousandth of a nugget inside.
            check(helper, iron == 12 || iron == 13, "expected 13 iron, got " + iron);
            check(helper, count(helper, POS.east(), ModItems.SCRAPS.get(Metal.GOLD).get()) == 2, "expected 2 gold");
            check(helper, count(helper, POS.east(), Items.STICK) == 1, "expected the stick");
            check(helper, machine.energy().getEnergyStored() == 320_000, "20,000 FE each, left " + machine.energy().getEnergyStored());
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void recyclerLosesMetalWithoutTheDismantler(GameTestHelper helper) {
        MachineBlockEntity machine = machine(helper, POS, ModBlocks.METAL_RECYCLER.get(), 400_000);
        helper.setBlock(POS.east(), Blocks.BARREL);
        for (int slot = 0; slot < 4; slot++) {
            machine.items().setStackInSlot(slot, new ItemStack(Items.IRON_HELMET));
        }
        insert(helper, ModItems.SCRAPS.get(Metal.COPPER).get(), 4);
        helper.startSequence().thenIdle(210).thenExecute(() -> {
            // 4 helmets are 20 ingots.
            check(helper, count(helper, POS.east(), Items.IRON_INGOT) == 15, "expected 15, got " + count(helper, POS.east(), Items.IRON_INGOT));
            check(helper, count(helper, POS.east(), Items.COPPER_INGOT) == 4, "scrap loses nothing");
            check(helper, machine.energy().getEnergyStored() == 300_000, "scrap needs a quarter, left " + machine.energy().getEnergyStored());
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void dismantlerFeedsTheRecycler(GameTestHelper helper) {
        machine(helper, POS, ModBlocks.DISMANTLER.get(), 400_000);
        machine(helper, POS.east(), ModBlocks.METAL_RECYCLER.get(), 400_000);
        helper.setBlock(POS.east(2), Blocks.BARREL);
        insert(helper, Items.IRON_CHESTPLATE, 1);
        insert(helper, Items.IRON_SWORD, 1);
        helper.startSequence().thenIdle(200).thenExecute(() -> {
            check(helper, count(helper, POS.east(2), Items.IRON_INGOT) == 10, "expected 10, got " + count(helper, POS.east(2), Items.IRON_INGOT));
            check(helper, items(helper, POS, Direction.UP).getStackInSlot(MachineBlockEntity.INPUTS).is(Items.STICK)
                    || items(helper, POS, Direction.UP).getStackInSlot(MachineBlockEntity.INPUTS + 1).is(Items.STICK), "the stick waits inside");
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void metalMachineSurvivesSavingAndBreaking(GameTestHelper helper) {
        MachineBlockEntity machine = machine(helper, POS, ModBlocks.METAL_RECYCLER.get(), 400_000);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        upgrade(helper, player, ModItems.ADVANCED_UPGRADE.get());
        upgrade(helper, player, ModItems.ELITE_UPGRADE.get());
        insert(helper, Items.IRON_SHOVEL, 1);
        insert(helper, Items.IRON_SHOVEL, 1);
        helper.startSequence().thenIdle(18).thenExecute(() -> {
            // 75 percent of 9 nuggets.
            var registries = helper.getLevel().registryAccess();
            var saved = machine.saveWithoutMetadata(registries);
            MachineBlockEntity copy = MetalBlockEntity.recycler(BlockPos.ZERO, machine.getBlockState());
            copy.loadWithComponents(saved, registries);
            check(helper, copy.saveWithoutMetadata(registries).equals(saved) && saved.getLongArray("Rest")[0] == 6750, "saved data changed: " + saved);
            helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
        }).thenIdle(2).thenExecute(() -> {
            helper.assertItemEntityCountIs(Items.IRON_SHOVEL, POS, 3, 1);
            helper.assertItemEntityCountIs(Items.IRON_NUGGET, POS, 3, 6);
            helper.assertItemEntityCountIs(ModBlocks.METAL_RECYCLER.get().asItem(), POS, 3, 1);
            helper.assertItemEntityCountIs(ModItems.ELITE_UPGRADE.get(), POS, 3, 1);
        }).thenSucceed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void dismantlerStopsWhenFull(GameTestHelper helper) {
        MachineBlockEntity machine = machine(helper, POS, ModBlocks.DISMANTLER.get(), 400_000);
        machine.items().setStackInSlot(MachineBlockEntity.INPUTS, new ItemStack(ModItems.SCRAPS.get(Metal.IRON).get(), 60));
        machine.items().setStackInSlot(MachineBlockEntity.INPUTS + 1, new ItemStack(Items.STICK, 64));
        machine.items().setStackInSlot(MachineBlockEntity.INPUTS + 2, new ItemStack(Items.STRING, 64));
        insert(helper, Items.IRON_CHESTPLATE, 1);
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            check(helper, machine.status() == MachineBlockEntity.Status.OUTPUT_FULL, "got " + machine.status());
            check(helper, machine.items().getStackInSlot(0).is(Items.IRON_CHESTPLATE)
                    && machine.items().getStackInSlot(MachineBlockEntity.INPUTS).getCount() == 60, "nothing may be lost");
            machine.items().setStackInSlot(MachineBlockEntity.INPUTS + 2, ItemStack.EMPTY);
        }).thenIdle(45).thenExecute(() ->
                check(helper, machine.items().getStackInSlot(MachineBlockEntity.INPUTS).getCount() == 64
                        && machine.items().getStackInSlot(MachineBlockEntity.INPUTS + 2).getCount() == 4, "the rest starts a new stack")
        ).thenSucceed();
    }

    /** Crafting something and taking it apart again must never give more than was put in. */
    @GameTest(template = ROOM)
    public static void craftingNeverCreatesMetal(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        var level = helper.getLevel();
        int checked = 0;
        for (var holder : level.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
            ItemStack result = holder.value().getResultItem(level.registryAccess());
            MetalValue value = MetalValue.of(result);
            if (value == null) {
                continue;
            }
            checked++;
            int in = holder.value().getIngredients().stream().mapToInt(ingredient -> java.util.Arrays.stream(ingredient.getItems())
                    .mapToInt(option -> nuggets(option, value.metal())).min().orElse(0)).sum();
            if (value.nuggets() * result.getCount() > in) {
                problems.add(holder.id() + " " + in + " -> " + value.nuggets() * result.getCount());
            }
            for (var part : value.parts()) {
                long used = holder.value().getIngredients().stream().filter(ingredient -> ingredient.test(part.stack())).count();
                if (part.count() * result.getCount() > used) {
                    problems.add(holder.id() + " gives too many " + part.item());
                }
            }
        }
        check(helper, checked > 40, "only " + checked + " recipes checked");
        check(helper, problems.isEmpty(), "recipes that create metal: " + problems);
        var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, Biogenic.id("scrap_metal"));
        for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            check(helper, stack.is(tag) == (MetalValue.of(stack) != null), "tag and values differ for " + item);
        }
        helper.succeed();
    }

    private static int nuggets(ItemStack stack, Metal metal) {
        MetalValue value = MetalValue.of(stack);
        return stack.is(metal.ingot()) ? 9 : metal.nugget() != null && stack.is(metal.nugget()) ? 1
                : stack.is(Items.IRON_BLOCK) && metal == Metal.IRON ? 81 : value != null && value.metal() == metal ? value.nuggets() : 0;
    }

    @GameTest(template = ROOM)
    public static void shredderSurvivesSavingAndBreaking(GameTestHelper helper) {
        ShredderBlockEntity shredder = shredder(helper, 400_000);
        insert(helper, Items.HAY_BLOCK, 2);
        helper.startSequence().thenIdle(25).thenExecute(() -> {
            var registries = helper.getLevel().registryAccess();
            var saved = shredder.saveWithoutMetadata(registries);
            ShredderBlockEntity copy = new ShredderBlockEntity(BlockPos.ZERO, shredder.getBlockState());
            copy.loadWithComponents(saved, registries);
            check(helper, copy.saveWithoutMetadata(registries).equals(saved) && saved.getLong("Shredded") > 0
                    && saved.getInt("Energy") > 0, "saved data changed: " + saved);
            helper.setBlock(POS, Blocks.AIR);
        }).thenIdle(2).thenExecute(() -> {
            helper.assertItemEntityCountIs(Items.HAY_BLOCK, POS, 3, 1);
            // One bale is worth 4.5 waste.
            helper.assertItemEntityCountIs(ModItems.SHREDDED_WASTE.get(), POS, 3, 4);
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void shredderKnowsItsLimits(GameTestHelper helper) {
        ShredderBlockEntity shredder = shredder(helper, 0);
        IItemHandler access = items(helper, POS, Direction.UP);
        check(helper, insert(helper, ModItems.SHREDDED_WASTE.get(), 1) == 0, "shredding twice would create gas");
        check(helper, insert(helper, Items.COBBLESTONE, 1) == 0, "stone is no trash");
        check(helper, insert(helper, Items.ROTTEN_FLESH, 64) == 64, "flesh is trash");
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            check(helper, shredder.status() == ShredderBlockEntity.Status.NO_ENERGY, "got " + shredder.status());
            check(helper, info(shredder).contains("Needs energy") && info(shredder).contains("0 / 400,000 FE"), info(shredder));
            check(helper, access.extractItem(0, 1, false).isEmpty(), "trash stays inside");
            shredder.energy().receiveEnergy(400_000, false);
            helper.setBlock(POS.above(), Blocks.REDSTONE_BLOCK);
        }).thenIdle(15).thenExecute(() -> {
            check(helper, shredder.status() == ShredderBlockEntity.Status.STOPPED, "redstone stops it");
            check(helper, access.extractItem(ShredderBlockEntity.INPUTS, 1, true).isEmpty(), "nothing made while stopped");
            helper.setBlock(POS.above(), Blocks.AIR);
            for (int slot = ShredderBlockEntity.INPUTS; slot < ShredderBlockEntity.SLOTS; slot++) {
                shredder.items().setStackInSlot(slot, new ItemStack(ModItems.SHREDDED_WASTE.get(), 64));
            }
        }).thenIdle(3).thenExecute(() -> {
            check(helper, shredder.status() == ShredderBlockEntity.Status.OUTPUT_FULL, "got " + shredder.status());
            check(helper, access.extractItem(ShredderBlockEntity.INPUTS, 9, false).getCount() == 9, "waste can be taken out");
        }).thenIdle(3).thenExecute(() -> {
            check(helper, shredder.status() == ShredderBlockEntity.Status.WORKING, "should go on");
            helper.assertBlockProperty(POS, MachineBlock.LIT, true);
        }).thenSucceed();
    }

    @GameTest(template = ROOM)
    public static void shredderMenuSorts(GameTestHelper helper) {
        ShredderBlockEntity shredder = shredder(helper, 0);
        shredder.items().setStackInSlot(ShredderBlockEntity.INPUTS, new ItemStack(ModItems.SHREDDED_WASTE.get(), 5));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(9, new ItemStack(Items.WHEAT, 64));
        player.getInventory().setItem(10, new ItemStack(Items.COBBLESTONE, 64));
        var menu = shredder.createMenu(1, player.getInventory(), player);
        menu.quickMoveStack(player, ShredderBlockEntity.SLOTS);
        menu.quickMoveStack(player, ShredderBlockEntity.SLOTS + 1);
        menu.quickMoveStack(player, ShredderBlockEntity.INPUTS);
        check(helper, shredder.items().getStackInSlot(0).getCount() == 64, "wheat should move in");
        check(helper, player.getInventory().getItem(0).is(Items.COBBLESTONE), "cobblestone should move to the hotbar");
        check(helper, player.getInventory().countItem(ModItems.SHREDDED_WASTE.get()) == 5
                && shredder.items().getStackInSlot(ShredderBlockEntity.INPUTS).isEmpty(), "waste should move out exactly once");
        check(helper, !menu.getSlot(ShredderBlockEntity.INPUTS).mayPlace(new ItemStack(Items.WHEAT)), "output takes nothing");
        helper.succeed();
    }

    /** Rotten flesh is worth 200,000 FE, and 400,000 FE after paying for the shredder. */
    @GameTest(template = ROOM)
    public static void shreddingDoublesTheEnergy(GameTestHelper helper) {
        ItemStack flesh = new ItemStack(Items.ROTTEN_FLESH);
        long energyPerGas = biogenic.Config.ENERGY_PER_GAS.get();
        long plain = biogenic.GasValue.of(flesh) * energyPerGas;
        long shredded = ShredderBlockEntity.shreddedValue(flesh) * energyPerGas / 100
                - ShredderBlockEntity.shreddedValue(flesh) * biogenic.Config.SHREDDER_ENERGY.get() / ShredderBlockEntity.wasteValue();
        check(helper, plain == 200_000 && shredded == 400_000, "got " + plain + " and " + shredded);
        helper.succeed();
    }

    /** Belt, shredder and digester without any help by hand. */
    @GameTest(template = ROOM, timeoutTicks = 420)
    public static void shredderFeedsTheDigester(GameTestHelper helper) {
        shredder(helper, 400_000);
        helper.setBlock(POS.west(), ModBlocks.CONVEYOR_BELT.get().defaultBlockState()
                .setValue(biogenic.conveyor.BeltBlock.FACING, Direction.EAST));
        BlockPos corner = POS.offset(1, -1, -1).above();
        BlockPos controller = digester(helper, corner, 3, 3, 3);
        helper.setBlock(corner.offset(0, 0, 1), ModBlocks.ITEM_PORT.get());
        items(helper, POS.west(), Direction.UP).insertItem(0, new ItemStack(Items.ROTTEN_FLESH, 3), false);
        helper.runAfterDelay(330, () -> {
            DigesterBlockEntity digester = helper.getBlockEntity(controller);
            check(helper, digester.isFormed(), "digester should be complete");
            // 2 of the 3 waste make a batch.
            check(helper, digester.gas().getFluidAmount() == 8400 && digester.trashCount() == 1, "got "
                    + digester.gas().getFluidAmount() + " mB, " + digester.trashCount() + " left");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void beltFeedsOnlyInputPorts(GameTestHelper helper) {
        BlockPos corner = new BlockPos(4, 1, 4);
        BlockPos controller = digester(helper, corner, 3, 3, 3);
        BlockPos port = corner.offset(0, 0, 1);
        helper.setBlock(port, ModBlocks.ITEM_PORTS.get(biogenic.Tier.ELITE).get().defaultBlockState().setValue(ItemPortBlock.OUTPUT, true));
        helper.setBlock(port.west(), ModBlocks.CONVEYOR_BELT.get().defaultBlockState()
                .setValue(biogenic.conveyor.BeltBlock.FACING, Direction.EAST));
        items(helper, port.west(), Direction.UP).insertItem(0, new ItemStack(ModItems.SHREDDED_WASTE.get()), false);
        helper.startSequence().thenIdle(40).thenExecute(() -> {
            DigesterBlockEntity digester = helper.getBlockEntity(controller);
            check(helper, digester.isFormed() && digester.trashCount() == 0, "outputs take nothing");
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
            BlockPos target = helper.absolutePos(port);
            wrench.getItem().onItemUseFirst(wrench, new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(target), Direction.WEST, target, false)));
        }).thenIdle(40).thenExecute(() ->
                check(helper, helper.<DigesterBlockEntity>getBlockEntity(controller).trashCount() == 1, "inputs take the waste from the belt")
        ).thenSucceed();
    }

    /** Closed box with input, gas port and a controller in the front (north). */
    private static BlockPos digester(GameTestHelper helper, BlockPos corner, int width, int height, int depth) {
        BlockPos top = corner.offset(width - 1, height - 1, depth - 1);
        for (BlockPos pos : BlockPos.betweenClosed(corner, top)) {
            boolean hollow = pos.getX() > corner.getX() && pos.getX() < top.getX() && pos.getY() > corner.getY()
                    && pos.getY() < top.getY() && pos.getZ() > corner.getZ() && pos.getZ() < top.getZ();
            helper.setBlock(pos, hollow ? Blocks.AIR : ModBlocks.PLANT_CASING.get());
        }
        helper.setBlock(corner.offset(0, 1, 1), ModBlocks.ITEM_PORT.get());
        helper.setBlock(corner.offset(width - 1, 1, 1), ModBlocks.GAS_PORT.get());
        BlockPos controller = corner.offset(1, 1, 0);
        helper.setBlock(controller, ModBlocks.DIGESTER_CONTROLLER.get().defaultBlockState()
                .setValue(ControllerBlock.FACING, Direction.NORTH));
        return controller;
    }

    // --- Storage ---

    private static void storage(GameTestHelper helper, BlockPos pos, StorageBlock block, Direction facing) {
        helper.setBlock(pos, block.defaultBlockState().setValue(StorageBlock.FACING, facing));
    }

    @GameTest(template = ROOM)
    public static void tankSitsInTheLine(GameTestHelper helper) {
        storage(helper, POS, ModBlocks.GAS_TANK.get(), Direction.EAST);
        GasTankBlockEntity tank = helper.getBlockEntity(POS);
        helper.setBlock(POS.west(), ModBlocks.GAS_PIPE.get());
        check(helper, gas(helper, POS.west(), Direction.WEST).fill(biogas(200), IFluidHandler.FluidAction.EXECUTE) == 200, "pipe should fill it");
        check(helper, gas(helper, POS, Direction.EAST).fill(biogas(200), IFluidHandler.FluidAction.EXECUTE) == 0, "front takes nothing");
        check(helper, gas(helper, POS, Direction.WEST).drain(200, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "sides give nothing");
        check(helper, gas(helper, POS, Direction.WEST).fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 10),
                IFluidHandler.FluidAction.EXECUTE) == 0, "no water");
        check(helper, gas(helper, POS, Direction.UP).fill(biogas(1_000_000), IFluidHandler.FluidAction.EXECUTE) == 639_800, "640,000 mB fit");
        check(helper, info(tank).equals("Biogas: 640,000 / 640,000 mB"), info(tank));
        // Second tank behind a pipe, so the first one has to push.
        helper.setBlock(POS.east(), ModBlocks.GAS_PIPE.get());
        storage(helper, POS.east(2), ModBlocks.GAS_TANK.get(), Direction.EAST);
        helper.runAfterDelay(20, () -> {
            GasTankBlockEntity second = helper.getBlockEntity(POS.east(2));
            check(helper, second.amount() >= 4500 && second.amount() <= 5250, "250 mB per tick through the pipe, got " + second.amount());
            check(helper, tank.amount() + second.amount() == 640_000, "no gas may appear or vanish");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void batterySitsInTheLine(GameTestHelper helper) {
        storage(helper, POS, ModBlocks.BATTERY.get(), Direction.EAST);
        BatteryBlockEntity battery = helper.getBlockEntity(POS);
        helper.setBlock(POS.west(), ModBlocks.POWER_CABLE.get());
        check(helper, energy(helper, POS.west(), Direction.WEST).receiveEnergy(6000, false) == 6000, "cable should fill it");
        check(helper, energy(helper, POS, Direction.EAST).receiveEnergy(10, false) == 0, "front takes nothing");
        check(helper, energy(helper, POS, Direction.WEST).extractEnergy(10, false) == 0, "sides give nothing");
        check(helper, energy(helper, POS, Direction.EAST).extractEnergy(1000, false) == 1000, "front gives");
        helper.setBlock(POS.east(), ModBlocks.POWER_CABLE.get());
        helper.setBlock(POS.east(2), Blocks.TARGET);
        helper.runAfterDelay(5, () -> {
            int arrived = TestEnergySink.at(helper.absolutePos(POS.east(2))).getEnergyStored();
            check(helper, arrived == 5000 && battery.amount() == 0, "5000 FE should arrive, got " + arrived);
            helper.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void turningSwapsTheSides(GameTestHelper helper) {
        storage(helper, POS, ModBlocks.GAS_TANK.get(), Direction.EAST);
        helper.setBlock(POS.north(), ModBlocks.GAS_PIPE.get());
        check(helper, gas(helper, POS.north(), Direction.UP).fill(biogas(100), IFluidHandler.FluidAction.EXECUTE) == 100, "side takes");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        BlockPos target = helper.absolutePos(POS);
        for (int i = 0; i < 3; i++) {
            wrench.getItem().onItemUseFirst(wrench, new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
        }
        helper.assertBlockProperty(POS, StorageBlock.FACING, Direction.NORTH);
        check(helper, gas(helper, POS.north(), Direction.UP).fill(biogas(100), IFluidHandler.FluidAction.EXECUTE) == 0, "now it is the front");
        check(helper, helper.<GasTankBlockEntity>getBlockEntity(POS).amount() == 100, "turning keeps the gas");
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void storagesKeepTheirContents(GameTestHelper helper) {
        storage(helper, POS, ModBlocks.BATTERY.get(), Direction.EAST);
        storage(helper, POS.south(3), ModBlocks.GAS_TANK.get(), Direction.EAST);
        energy(helper, POS, Direction.UP).receiveEnergy(10_000_000, false);
        BatteryBlockEntity battery = helper.getBlockEntity(POS);
        helper.startSequence().thenIdle(12).thenExecute(() -> {
            helper.assertBlockProperty(POS, StorageBlock.FILL, 4);
            check(helper, helper.getBlockState(POS).getAnalogOutputSignal(helper.getLevel(), helper.absolutePos(POS)) == 7, "half full for comparators");
            var registries = helper.getLevel().registryAccess();
            BatteryBlockEntity copy = new BatteryBlockEntity(BlockPos.ZERO, battery.getBlockState());
            copy.loadWithComponents(battery.saveWithoutMetadata(registries), registries);
            check(helper, copy.amount() == 10_000_000, "saving keeps the energy");
            helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
            helper.getLevel().destroyBlock(helper.absolutePos(POS.south(3)), true);
        }).thenIdle(2).thenExecute(() -> {
            ItemStack full = dropped(helper, ModBlocks.BATTERY.get());
            check(helper, full.getOrDefault(ModComponents.ENERGY.get(), 0) == 10_000_000, "the item should hold the energy: " + full.getComponentsPatch());
            check(helper, full.isBarVisible() && full.getBarWidth() > 0, "the item should show it");
            check(helper, ItemStack.isSameItemSameComponents(dropped(helper, ModBlocks.GAS_TANK.get()), ModBlocks.GAS_TANK.toStack()),
                    "empty tanks should stack with new ones");
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, full);
            BlockPos floor = helper.absolutePos(POS.below());
            ((BlockItem) full.getItem()).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, full,
                    new BlockHitResult(Vec3.atCenterOf(floor.above()), Direction.UP, floor.above(), false)));
            check(helper, helper.<BatteryBlockEntity>getBlockEntity(POS).amount() == 10_000_000, "placing brings it back");
            check(helper, full.isEmpty(), "the item is used up");
        }).thenSucceed();
    }

    private static ItemStack dropped(GameTestHelper helper, Block block) {
        return helper.getEntities(net.minecraft.world.entity.EntityType.ITEM).stream().map(ItemEntity::getItem)
                .filter(stack -> stack.is(block.asItem())).findFirst().orElse(ItemStack.EMPTY);
    }

    // --- Advancements and texts ---

    // Runs on its own, plants of other tests would count as well.
    @GameTest(template = ROOM, batch = "advancements")
    public static void advancementsWork(GameTestHelper helper) {
        var advancements = helper.getLevel().getServer().getAdvancements();
        List<String> names = List.of("root", "digester", "compost", "biggest_digester", "power_plant", "storage", "shredder",
                "conveyor", "scanner", "collector");
        for (String name : names) {
            var advancement = advancements.get(Biogenic.id(name));
            check(helper, advancement != null && advancement.value().display().isPresent(), name + " is missing");
            String title = advancement.value().display().get().getTitle().getString();
            check(helper, !title.contains("advancements."), "no text for " + name);
        }
        BlockPos corner = new BlockPos(1, 1, 5);
        BlockPos controller = digester(helper, corner, 7, 10, 7);
        BlockPos hole = corner.offset(6, 9, 6);
        helper.setBlock(hole, Blocks.AIR);
        ServerPlayer player = playerInLevel(helper);
        player.moveTo(helper.absoluteVec(new Vec3(3, 1, 2)));
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            check(helper, !done(player, "digester"), "not complete yet");
            helper.setBlock(hole, ModBlocks.PLANT_CASING.get());
        }).thenIdle(3).thenExecute(() -> {
            check(helper, helper.<DigesterBlockEntity>getBlockEntity(controller).isFormed(), "should be complete");
            check(helper, done(player, "digester") && done(player, "biggest_digester"), "advancements for the biggest digester");
            check(helper, !done(player, "power_plant"), "wrong advancement");
            player.getInventory().add(new ItemStack(ModItems.SHREDDED_WASTE.get()));
            net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), new ItemStack(ModItems.SHREDDED_WASTE.get()));
            check(helper, done(player, "shredder"), "shredded waste");
            helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }).thenSucceed();
    }

    /** Does not log in, because other mods would greet the player with packets that the fake connection does not know. */
    private static ServerPlayer playerInLevel(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tester"), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(server, connection, player, cookie);
        player.moveTo(helper.absoluteVec(new Vec3(3, 1, 2)));
        helper.getLevel().addNewPlayer(player);
        return player;
    }

    private static boolean done(ServerPlayer player, String name) {
        return player.getAdvancements().getOrStartProgress(player.getServer().getAdvancements().get(Biogenic.id(name))).isDone();
    }

    @GameTest(template = ROOM)
    public static void oldTierNamesStillLoad(GameTestHelper helper) {
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        for (String name : List.of("item_port", "gas_port", "energy_port", "gas_pipe", "power_cable")) {
            for (var tier : java.util.Map.of("large_", "advanced_", "huge_", "elite_").entrySet()) {
                var renamed = Biogenic.id(tier.getValue() + name);
                check(helper, blocks.containsKey(renamed) && blocks.get(Biogenic.id(tier.getKey() + name)) == blocks.get(renamed)
                        && items.get(Biogenic.id(tier.getKey() + name)) == items.get(renamed), tier.getKey() + name + " is lost");
            }
        }
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void everythingHasAName(GameTestHelper helper) {
        for (var entry : ModItems.ITEMS.getEntries()) {
            String name = new ItemStack(entry.get()).getHoverName().getString();
            check(helper, !name.contains("biogenic."), "no name for " + entry.getId());
        }
        helper.succeed();
    }
}
