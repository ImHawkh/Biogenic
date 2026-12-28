package biogenic.test;

import biogenic.Biogenic;
import biogenic.compat.BiogenicJeiPlugin;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;

/** Opens JEI pages for the screenshots. */
@JeiPlugin
public class TestJeiPlugin implements IModPlugin {
    private static IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return Biogenic.id("test");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
    }

    static void show(int page) {
        List<RecipeType<?>> types = List.of(BiogenicJeiPlugin.DIGESTING, BiogenicJeiPlugin.SHREDDING, BiogenicJeiPlugin.BURNING,
                BiogenicJeiPlugin.DISMANTLING, BiogenicJeiPlugin.RECYCLING, BiogenicJeiPlugin.INCINERATING, BiogenicJeiPlugin.PRESSING, BiogenicJeiPlugin.GROWING);
        runtime.getRecipesGui().showTypes(List.of(types.get(page)));
    }
}
