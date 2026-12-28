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

    private final Supplier<DataComponentType<Integer>> component;
    private final IntSupplier capacity;
    private final BiFunction<Long, Long, Component> text;
    private final int color;

    public StorageItem(Block block, Supplier<DataComponentType<Integer>> component, IntSupplier capacity,
                       BiFunction<Long, Long, Component> text, int color, Properties properties) {
        super(block, properties);
        this.component = component;
        this.capacity = capacity;
        this.text = text;
        this.color = color;
    }

    private int amount(ItemStack stack) {
        return stack.getOrDefault(component.get(), 0);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        // The capacity is only known inside of a world.
        if (Config.SPEC.isLoaded()) {
            lines.add(text.apply((long) amount(stack), (long) capacity.getAsInt()).copy().withStyle(ChatFormatting.GRAY));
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
        return color;
    }
}
