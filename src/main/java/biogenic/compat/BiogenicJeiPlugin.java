package biogenic.compat;

import biogenic.Biogenic;
import biogenic.Config;
import biogenic.FuelValue;
import biogenic.GasValue;
import biogenic.InfoSource;
import biogenic.client.DigesterScreen;
import biogenic.client.IncineratorScreen;
import biogenic.client.MachineScreen;
import biogenic.client.PowerPlantScreen;
import biogenic.machine.Metal;
import biogenic.machine.MetalValue;
import biogenic.machine.ShredderBlockEntity;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import com.google.common.math.LongMath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Function;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;

/** Only loaded when JEI is installed. */
@SuppressWarnings("removal") // The newer arrow methods do not exist in older versions of JEI 19.
@JeiPlugin
public class BiogenicJeiPlugin implements IModPlugin {
    /** One batch of a single kind of trash. */
    public record Digesting(ItemStack trash, int gas) {
    }

    public record Shredding(ItemStack trash, ItemStack waste) {
    }

    /** Used by dismantler and recycler. */
    public record MetalWork(ItemStack input, List<ItemStack> products, int ticks, long energy) {
    }

    public record Burning(int gas, long energy) {
    }

    /** All items that burn equally well. */
    public record Incinerating(List<ItemStack> fuel, int gas) {
    }

    /** Used by diamond press and growth chamber. */
    public record GasWork(ItemStack input, Fluid fluid, int gas, int ticks, long energy, ItemStack output) {
    }

    public static final RecipeType<Digesting> DIGESTING = RecipeType.create(Biogenic.MOD_ID, "digesting", Digesting.class);
    public static final RecipeType<Shredding> SHREDDING = RecipeType.create(Biogenic.MOD_ID, "shredding", Shredding.class);
    public static final RecipeType<MetalWork> DISMANTLING = RecipeType.create(Biogenic.MOD_ID, "dismantling", MetalWork.class);
    public static final RecipeType<MetalWork> RECYCLING = RecipeType.create(Biogenic.MOD_ID, "recycling", MetalWork.class);
    public static final RecipeType<Burning> BURNING = RecipeType.create(Biogenic.MOD_ID, "burning", Burning.class);
    public static final RecipeType<Incinerating> INCINERATING = RecipeType.create(Biogenic.MOD_ID, "incinerating", Incinerating.class);
    public static final RecipeType<GasWork> PRESSING = RecipeType.create(Biogenic.MOD_ID, "pressing", GasWork.class);
    public static final RecipeType<GasWork> GROWING = RecipeType.create(Biogenic.MOD_ID, "growing", GasWork.class);
    private static final int GAS_SHOWN = 1000;
    private static final int TEXT_COLOR = 0xFF404040;

    @Override
    public ResourceLocation getPluginUid() {
        return Biogenic.id("jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new DigestingCategory(gui), new ShreddingCategory(gui),
                new MetalCategory(DISMANTLING, gui, ModBlocks.DISMANTLER), new MetalCategory(RECYCLING, gui, ModBlocks.METAL_RECYCLER), new BurningCategory(gui),
                new IncineratingCategory(gui), new GasWorkCategory(PRESSING, gui, ModBlocks.DIAMOND_PRESS),
                new GasWorkCategory(GROWING, gui, ModBlocks.GROWTH_CHAMBER));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(ModBlocks.DIGESTER_CONTROLLER.toStack(), DIGESTING);
        registration.addRecipeCatalyst(ModBlocks.SHREDDER.toStack(), SHREDDING);
        registration.addRecipeCatalyst(ModBlocks.DISMANTLER.toStack(), DISMANTLING);
        registration.addRecipeCatalyst(ModBlocks.METAL_RECYCLER.toStack(), RECYCLING);
        registration.addRecipeCatalyst(ModBlocks.POWER_PLANT_CONTROLLER.toStack(), BURNING);
        registration.addRecipeCatalyst(ModBlocks.INCINERATOR_CONTROLLER.toStack(), INCINERATING);
        registration.addRecipeCatalyst(ModBlocks.DIAMOND_PRESS.toStack(), PRESSING);
        registration.addRecipeCatalyst(ModBlocks.GROWTH_CHAMBER.toStack(), GROWING);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(DIGESTING, trash(BiogenicJeiPlugin::digesting));
        registration.addRecipes(SHREDDING, ShredderBlockEntity.wasteValue() == 0 ? List.of()
                : trash(stack -> ShredderBlockEntity.isShreddable(stack) ? shredding(stack) : null));
        List<ItemStack> metals = BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(stack -> MetalValue.of(stack) != null).toList();
        registration.addRecipes(DISMANTLING, metals.stream().map(stack -> metalWork(stack, true)).toList());
        List<MetalWork> recycling = new ArrayList<>();
        for (Metal metal : Metal.values()) {
            recycling.add(new MetalWork(new ItemStack(metal.scrap()), List.of(new ItemStack(metal.ingot())),
                    Math.ceilDiv(Config.METAL_TICKS.get(), 4), Config.METAL_ENERGY.get() / 4));
        }
        metals.forEach(stack -> recycling.add(metalWork(stack, false)));
        registration.addRecipes(RECYCLING, recycling);
        registration.addRecipes(BURNING, List.of(new Burning(GAS_SHOWN, (long) GAS_SHOWN * Config.ENERGY_PER_GAS.get())));
        registration.addRecipes(PRESSING, List.of(new GasWork(new ItemStack(Items.COAL, Config.PRESS_COAL.get()),
                ModFluids.CARBON_DIOXIDE.get(), Config.PRESS_CARBON_DIOXIDE.get(), Config.PRESS_TICKS.get(), Config.PRESS_ENERGY.get(),
                ModItems.ROUGH_DIAMOND.toStack())));
        registration.addRecipes(GROWING, List.of(new GasWork(ModItems.ROUGH_DIAMOND.toStack(), ModFluids.BIOGAS.get(),
                Config.CHAMBER_GAS.get(), Config.CHAMBER_TICKS.get(), Config.CHAMBER_ENERGY.get(),
                new ItemStack(Items.DIAMOND, Config.CHAMBER_DIAMONDS.get()))));
        TreeMap<Integer, List<ItemStack>> fuels = new TreeMap<>(Comparator.reverseOrder());
        BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(stack -> FuelValue.of(stack) > 0)
                .forEach(stack -> fuels.computeIfAbsent(FuelValue.of(stack), gas -> new ArrayList<>()).add(stack));
        registration.addRecipes(INCINERATING, fuels.entrySet().stream()
                .map(entry -> new Incinerating(entry.getValue(), entry.getKey())).toList());
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(DigesterScreen.class, 94, 36, 22, 16, DIGESTING);
        registration.addRecipeClickArea(PowerPlantScreen.class, 80, 24, 16, 16, BURNING);
        registration.addRecipeClickArea(IncineratorScreen.class, IncineratorScreen.FLAME_X, IncineratorScreen.FLAME_Y, 16, 16, INCINERATING);
        machine(registration, MachineScreen.Shredder.class, SHREDDING);
        machine(registration, MachineScreen.Dismantler.class, DISMANTLING);
        machine(registration, MachineScreen.MetalRecycler.class, RECYCLING);
        machine(registration, MachineScreen.DiamondPress.class, PRESSING);
        machine(registration, MachineScreen.GrowthChamber.class, GROWING);
    }

    private static void machine(IGuiHandlerRegistration registration, Class<? extends MachineScreen> screen, RecipeType<?> type) {
        registration.addRecipeClickArea(screen, MachineScreen.ARROW_X, MachineScreen.ARROW_Y,
                MachineScreen.ARROW_WIDTH, MachineScreen.ARROW_HEIGHT, type);
    }

    private static <T> List<T> trash(Function<ItemStack, T> recipe) {
        return BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(stack -> GasValue.of(stack) > 0)
                .map(recipe).filter(java.util.Objects::nonNull).toList();
    }

    public static Digesting digesting(ItemStack stack) {
        int value = GasValue.of(stack);
        int count = Math.ceilDiv(Config.BATCH_GAS.get(), value);
        return new Digesting(stack.copyWithCount(count), value * count);
    }

    /** The smallest numbers that work out without a rest. */
    public static Shredding shredding(ItemStack stack) {
        long value = ShredderBlockEntity.shreddedValue(stack);
        long needed = ShredderBlockEntity.wasteValue();
        long divisor = LongMath.gcd(value, needed);
        return new Shredding(stack.copyWithCount((int) (needed / divisor)),
                new ItemStack(ModItems.SHREDDED_WASTE.get(), (int) (value / divisor)));
    }

    /** The smallest numbers that work out without a rest. */
    public static MetalWork metalWork(ItemStack stack, boolean dismantles) {
        MetalValue value = MetalValue.of(stack);
        long amount = value.amount(stack, dismantles ? 100 : Config.RECYCLER_PERCENT.get());
        long divisor = LongMath.gcd(amount, MetalValue.INGOT);
        int count = (int) (MetalValue.INGOT / divisor);
        Metal metal = value.metal();
        List<ItemStack> products = new ArrayList<>();
        products.add(new ItemStack(dismantles ? metal.scrap() : metal.ingot(), (int) (amount / divisor)));
        if (dismantles) {
            value.parts().forEach(part -> products.add(new ItemStack(part.item(), part.count() * count)));
        }
        return new MetalWork(stack.copyWithCount(count), products, Config.METAL_TICKS.get() * count,
                (long) Config.METAL_ENERGY.get() * count);
    }

    private abstract static class Category<T> implements IRecipeCategory<T> {
        private final RecipeType<T> type;
        private final IDrawable icon;
        private final int width;

        Category(RecipeType<T> type, IGuiHelper gui, ItemLike icon, int width) {
            this.type = type;
            this.icon = gui.createDrawableItemLike(icon);
            this.width = width;
        }

        @Override
        public RecipeType<T> getRecipeType() {
            return type;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("jei.biogenic." + type.getUid().getPath());
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return 26;
        }
    }

    private static class DigestingCategory extends Category<Digesting> {
        DigestingCategory(IGuiHelper gui) {
            super(DIGESTING, gui, ModBlocks.DIGESTER_CONTROLLER, 142);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Digesting recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 5).setStandardSlotBackground().addItemStack(recipe.trash());
            builder.addOutputSlot(52, 5).setStandardSlotBackground().addItemStack(new ItemStack(ModItems.COMPOST.get()));
            builder.addOutputSlot(74, 5).setStandardSlotBackground().setFluidRenderer(recipe.gas(), false, 16, 16)
                    .addFluidStack(ModFluids.BIOGAS.get(), recipe.gas());
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, Digesting recipe, IFocusGroup focuses) {
            builder.addAnimatedRecipeArrow(Config.BATCH_TICKS.get()).setPosition(23, 5);
            builder.addText(Component.literal(InfoSource.number(recipe.gas()) + " mB"), 48, 10).setPosition(94, 9).setColor(TEXT_COLOR);
        }
    }

    private static class ShreddingCategory extends Category<Shredding> {
        ShreddingCategory(IGuiHelper gui) {
            super(SHREDDING, gui, ModBlocks.SHREDDER, 142);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Shredding recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 5).setStandardSlotBackground().addItemStack(recipe.trash());
            builder.addOutputSlot(52, 5).setStandardSlotBackground().addItemStack(recipe.waste());
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, Shredding recipe, IFocusGroup focuses) {
            builder.addAnimatedRecipeArrow(Config.SHREDDER_TICKS.get() * recipe.waste().getCount()).setPosition(23, 5);
            long energy = (long) Config.SHREDDER_ENERGY.get() * recipe.waste().getCount();
            builder.addText(energyText(energy), 68, 10).setPosition(74, 9).setColor(TEXT_COLOR);
        }
    }

    private static class MetalCategory extends Category<MetalWork> {
        MetalCategory(RecipeType<MetalWork> type, IGuiHelper gui, ItemLike icon) {
            super(type, gui, icon, 172);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, MetalWork recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 5).setStandardSlotBackground().addItemStack(recipe.input());
            for (int i = 0; i < recipe.products().size(); i++) {
                builder.addOutputSlot(52 + i * 18, 5).setStandardSlotBackground().addItemStack(recipe.products().get(i));
            }
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, MetalWork recipe, IFocusGroup focuses) {
            builder.addAnimatedRecipeArrow(recipe.ticks()).setPosition(23, 5);
            builder.addText(energyText(recipe.energy()), 64, 10).setPosition(108, 9).setColor(TEXT_COLOR);
        }
    }

    private static class BurningCategory extends Category<Burning> {
        BurningCategory(IGuiHelper gui) {
            super(BURNING, gui, ModBlocks.POWER_PLANT_CONTROLLER, 142);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Burning recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 5).setStandardSlotBackground().setFluidRenderer(recipe.gas(), false, 16, 16)
                    .addFluidStack(ModFluids.BIOGAS.get(), recipe.gas());
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, Burning recipe, IFocusGroup focuses) {
            builder.addAnimatedRecipeArrow(100).setPosition(23, 5);
            builder.addText(energyText(recipe.energy()), 88, 10).setPosition(54, 9).setColor(TEXT_COLOR);
        }
    }

    private static class IncineratingCategory extends Category<Incinerating> {
        IncineratingCategory(IGuiHelper gui) {
            super(INCINERATING, gui, ModBlocks.INCINERATOR_CONTROLLER, 172);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, Incinerating recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 5).setStandardSlotBackground().addItemStacks(recipe.fuel());
            builder.addOutputSlot(52, 5).setStandardSlotBackground().setFluidRenderer(recipe.gas(), false, 16, 16)
                    .addFluidStack(ModFluids.CARBON_DIOXIDE.get(), recipe.gas());
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, Incinerating recipe, IFocusGroup focuses) {
            builder.addAnimatedRecipeArrow(Math.max(1, recipe.gas() / Config.INCINERATOR_GAS.get())).setPosition(23, 5);
            builder.addText(Component.literal(InfoSource.number(recipe.gas()) + " mB"), 46, 10).setPosition(74, 9).setColor(TEXT_COLOR);
            builder.addText(energyText((long) recipe.gas() * Config.INCINERATOR_ENERGY.get()), 52, 10).setPosition(120, 9).setColor(TEXT_COLOR);
        }
    }

    private static class GasWorkCategory extends Category<GasWork> {
        GasWorkCategory(RecipeType<GasWork> type, IGuiHelper gui, ItemLike machine) {
            super(type, gui, machine, 172);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, GasWork recipe, IFocusGroup focuses) {
            builder.addInputSlot(1, 5).setStandardSlotBackground().addItemStack(recipe.input());
            builder.addInputSlot(19, 5).setStandardSlotBackground().setFluidRenderer(recipe.gas(), false, 16, 16)
                    .addFluidStack(recipe.fluid(), recipe.gas());
            builder.addOutputSlot(70, 5).setStandardSlotBackground().addItemStack(recipe.output());
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder builder, GasWork recipe, IFocusGroup focuses) {
            builder.addAnimatedRecipeArrow(recipe.ticks()).setPosition(41, 5);
            builder.addText(Component.literal(InfoSource.number(recipe.gas()) + " mB"), 80, 10).setPosition(92, 3).setColor(TEXT_COLOR);
            builder.addText(energyText(recipe.energy()), 80, 10).setPosition(92, 14).setColor(TEXT_COLOR);
        }
    }

    private static Component energyText(long energy) {
        return Component.translatable("jei.biogenic.energy", InfoSource.number(energy));
    }
}
