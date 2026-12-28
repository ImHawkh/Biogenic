package biogenic.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LevelEvent;

/** Works like bone meal, but on a 3x3 area. */
public class CompostItem extends Item {
    public CompostItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos center = context.getClickedPos();
        if (level.getBlockState(center).getBlock() instanceof FarmBlock) {
            center = center.above();
        }
        boolean grew = false;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            BlockPos target = pos.immutable();
            // The dummy stack takes the cost, so the whole area only uses one compost.
            if (BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, target, context.getPlayer())) {
                grew = true;
                if (!level.isClientSide) {
                    level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH, target, 15);
                }
            }
        }
        if (!grew) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            context.getItemInHand().consume(1, context.getPlayer());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
