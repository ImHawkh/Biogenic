package biogenic.compat;

import biogenic.Biogenic;
import biogenic.Config;
import biogenic.GasValue;
import biogenic.InfoSource;
import biogenic.client.DigesterScreen;
import biogenic.client.PowerPlantScreen;
import biogenic.client.ShredderScreen;
import biogenic.registry.ModBlocks;
import biogenic.registry.ModFluids;
import biogenic.registry.ModItems;
import biogenic.shredder.ShredderBlockEntity;
import com.google.common.math.LongMath;
import java.util.List;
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
import net.minecraft.world.level.ItemLike;

/** Only loaded when JEI is installed. */
@SuppressWarnings("removal") // The newer arrow methods do not exist in older versions of JEI 19.
@JeiPlugin
public class BiogenicJeiPlugin implements IModPlugin {
    /** One batch of a single kind of trash. */
    public record Digesting(ItemStack trash, int gas) {
    }

    public record Shredding(ItemStack trash, ItemStack waste) {
    }

    public record Burning(int gas, long energy) {
    }

    public static final RecipeType<Digesting> DIGESTING = RecipeType.create(Biogenic.MOD_ID, "digesting", Digesting.class);
    public static final RecipeType<Shredding> SHREDDING = RecipeType.create(Biogenic.MOD_ID, "shredding", Shredding.class);
    public static final RecipeType<Burning> BURNING = RecipeType.create(Biogenic.MOD_ID, "burning", Burning.class);
    private static final int GAS_SHOWN = 1000;
    private static final int TEXT_COLOR = 0xFF404040;

    @Override
    public ResourceLocation getPluginUid() {
        return Biogenic.id("jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new DigestingCategory(gui), new ShreddingCategory(gui), new BurningCategory(gui));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(ModBlocks.DIGESTER_CONTROLLER.toStack(), DIGESTING);
        registration.addRecipeCatalyst(ModBlocks.SHREDDER.toStack(), SHREDDING);
        registration.addRecipeCatalyst(ModBlocks.POWER_PLANT_CONTROLLER.toStack(), BURNING);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(DIGESTING, trash(BiogenicJeiPlugin::digesting));
        registration.addRecipes(SHREDDING, ShredderBlockEntity.wasteValue() == 0 ? List.of()
                : trash(stack -> ShredderBlockEntity.isShreddable(stack) ? shredding(stack) : null));
        registration.addRecipes(BURNING, List.of(new Burning(GAS_SHOWN, (long) GAS_SHOWN * Config.ENERGY_PER_GAS.get())));
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(DigesterScreen.class, 94, 36, 22, 16, DIGESTING);
        registration.addRecipeClickArea(PowerPlantScreen.class, 80, 24, 16, 16, BURNING);
        registration.addRecipeClickArea(ShredderScreen.class, ShredderScreen.ARROW_X, ShredderScreen.ARROW_Y,
                ShredderScreen.ARROW_WIDTH, ShredderScreen.ARROW_HEIGHT, SHREDDING);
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

    private static Component energyText(long energy) {
        return Component.translatable("jei.biogenic.energy", InfoSource.number(energy));
    }
}
