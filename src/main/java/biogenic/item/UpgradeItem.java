package biogenic.item;

import biogenic.Tier;
import biogenic.machine.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Makes a placed machine faster. The machine gives it back when it is broken. */
public class UpgradeItem extends Item {
    private final Tier tier;

    public UpgradeItem(Tier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    // Runs before the block opens its menu.
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();
        if (player == null || !player.mayBuild() || !(state.getBlock() instanceof MachineBlock)) {
            return InteractionResult.PASS;
        }
        int missing = tier.ordinal() - state.getValue(MachineBlock.TIER).ordinal();
        if (missing <= 0) {
            return InteractionResult.PASS;
        }
        if (missing > 1) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.biogenic.advanced_first"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(MachineBlock.TIER, tier), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.6F, 1);
            stack.consume(1, player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
