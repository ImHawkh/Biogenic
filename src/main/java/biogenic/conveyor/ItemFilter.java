package biogenic.conveyor;

import biogenic.registry.ModComponents;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * A filter is a sample item. A component on it tells what else counts as a match: "#tag" for a whole group, "@mod" for
 * everything from one mod. Without the component only the same item matches, no matter how damaged it is.
 */
public final class ItemFilter {
    private static final String GROUP = "#";
    private static final String MOD = "@";

    public static ItemStack of(ItemStack sample) {
        return new ItemStack(sample.getItem());
    }

    private static String match(ItemStack filter) {
        return filter.getOrDefault(ModComponents.MATCH, "");
    }

    private static String modOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    public static boolean matches(ItemStack filter, ItemStack stack) {
        if (filter.isEmpty()) {
            return false;
        }
        String match = match(filter);
        if (match.startsWith(GROUP)) {
            ResourceLocation group = ResourceLocation.tryParse(match.substring(1));
            return group != null && stack.is(TagKey.create(Registries.ITEM, group));
        }
        return match.startsWith(MOD) ? modOf(stack).equals(match.substring(1)) : ItemStack.isSameItem(filter, stack);
    }

    /** Next or previous way to match: the item, each of its groups, its mod. */
    public static ItemStack cycle(ItemStack filter, int step) {
        List<String> options = new ArrayList<>();
        filter.getTags().map(tag -> GROUP + tag.location()).sorted().forEach(options::add);
        options.addFirst("");
        options.add(MOD + modOf(filter));
        String next = options.get(Math.floorMod(Math.max(0, options.indexOf(match(filter))) + step, options.size()));
        ItemStack changed = of(filter);
        if (!next.isEmpty()) {
            changed.set(ModComponents.MATCH, next);
        }
        return changed;
    }

    public static Component describe(ItemStack filter) {
        String match = match(filter);
        if (match.startsWith(GROUP)) {
            return Component.translatable("gui.biogenic.match.group", match);
        }
        if (match.startsWith(MOD)) {
            String mod = match.substring(1);
            return Component.translatable("gui.biogenic.match.mod", ModList.get().getModContainerById(mod)
                    .map(container -> container.getModInfo().getDisplayName()).orElse(mod));
        }
        return Component.translatable("gui.biogenic.match.item");
    }

    private ItemFilter() {
    }
}
