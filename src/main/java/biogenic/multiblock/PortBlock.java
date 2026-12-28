package biogenic.multiblock;

import biogenic.Config;
import biogenic.Tier;
import biogenic.Transport;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Wall block that connects a plant to the outside. The controller decides what goes in or out. */
public class PortBlock extends BaseEntityBlock {
    private final Transport transport;
    private final Tier tier;

    public PortBlock(Transport transport, Tier tier, Properties properties) {
        super(properties);
        this.transport = transport;
        this.tier = tier;
    }

    public Transport transport() {
        return transport;
    }

    public Tier tier() {
        return tier;
    }

    static boolean is(BlockState state, Transport transport) {
        return state.getBlock() instanceof PortBlock port && port.transport == transport;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        // The limits are only known inside of a world.
        if (Config.SPEC.isLoaded()) {
            lines.add(transport.limitText(transport.limit(tier)).copy().withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new PortBlock(transport, tier, properties));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PortBlockEntity(pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        ControllerTracker.blockChanged(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        ControllerTracker.blockChanged(level, pos);
    }
}
