package biogenic.multiblock;

import biogenic.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Spins as fast as the power plant works. */
public class FlywheelBlockEntity extends BlockEntity {
    private static final float DEGREES_PER_TICK = 24;
    private static final int STEPS = 4;
    /** Without news from the controller the wheel runs out. */
    private static final int TIMEOUT = 20;

    private int step;
    private int ticksSinceUpdate;
    // Client only.
    private float speed;
    private float angle;
    private float previousAngle;

    public FlywheelBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLYWHEEL.get(), pos, state);
    }

    /** @param share 0 to 1 of the full speed */
    void setSpeed(float share) {
        ticksSinceUpdate = 0;
        setStep(Mth.ceil(share * STEPS));
    }

    private void setStep(int newStep) {
        if (step != newStep) {
            step = newStep;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    void tick() {
        if (!level.isClientSide) {
            if (++ticksSinceUpdate > TIMEOUT) {
                setStep(0);
            }
            return;
        }
        speed = Mth.lerp(0.05F, speed, step / (float) STEPS);
        previousAngle = angle;
        angle += speed * DEGREES_PER_TICK;
        if (angle >= 360) {
            angle -= 360;
            previousAngle -= 360;
        }
    }

    public float angle(float partialTick) {
        return Mth.lerp(partialTick, previousAngle, angle);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Step", step);
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        step = tag.getInt("Step");
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
