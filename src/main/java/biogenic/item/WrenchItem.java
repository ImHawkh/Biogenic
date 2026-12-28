package biogenic.item;

import biogenic.Biogenic;
import biogenic.machine.MachineBlock;
import biogenic.machine.MachineBlockEntity;
import biogenic.multiblock.ItemPortBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Use: switch or rotate a block. Sneak and use: pick it up. */
public class WrenchItem extends Item {
    public WrenchItem(Properties properties) {
        super(properties);
    }

    private static boolean isOurs(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(Biogenic.MOD_ID);
    }

    // Lets the wrench collect drops when it breaks one of our blocks.
    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return isOurs(state) || super.isCorrectToolForDrops(stack, state);
    }

    // Runs before the block opens its menu.
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();
        if (player == null || !isOurs(state) || context.getHand() != InteractionHand.MAIN_HAND || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (player.isSecondaryUseActive()) {
            // Uses the normal break path, so land claims and other protections still apply.
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.gameMode.destroyBlock(pos);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        BlockState changed = null;
        if (state.hasProperty(ItemPortBlock.OUTPUT)) {
            changed = state.cycle(ItemPortBlock.OUTPUT);
        } else if (state.getBlock() instanceof MachineBlock) {
            changed = state.setValue(MachineBlock.FACING,
                    MachineBlockEntity.nextFront(level, pos, state.getValue(MachineBlock.FACING)));
        } else if (state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            changed = state.setValue(HorizontalDirectionalBlock.FACING,
                    state.getValue(HorizontalDirectionalBlock.FACING).getClockWise());
        }
        if (changed == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, changed, Block.UPDATE_ALL);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
