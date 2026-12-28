package biogenic.storage;

import biogenic.Config;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** Shows what is inside of a packed up tank or battery. */
public class StorageItem extends BlockItem {
    private static final int BAR_WIDTH = 13;

    /** Something that can be inside. */
    public record Content(Supplier<DataComponentType<Integer>> component, BiFunction<Long, Long, Component> text, int color) {
    }

    private final IntSupplier capacity;
    private final List<Content> contents;

    /** The first content is shown while the storage is empty. */
    public StorageItem(Block block, IntSupplier capacity, Properties properties, Content... contents) {
        super(block, properties);
        this.capacity = capacity;
        this.contents = List.of(contents);
    }

    private Content content(ItemStack stack) {
        return contents.stream().filter(content -> stack.getOrDefault(content.component().get(), 0) > 0).findFirst()
                .orElse(contents.getFirst());
    }

    private int amount(ItemStack stack) {
        return stack.getOrDefault(content(stack).component().get(), 0);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        // The capacity is only known inside of a world.
        if (Config.SPEC.isLoaded()) {
            lines.add(content(stack).text().apply((long) amount(stack), (long) capacity.getAsInt()).copy().withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return amount(stack) > 0 && Config.SPEC.isLoaded();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return StorageBlockEntity.share(amount(stack), capacity.getAsInt(), BAR_WIDTH);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return content(stack).color();
    }
}
