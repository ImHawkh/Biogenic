package biogenic.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Loops that start and stop together with their machine. Only one for each machine. */
public final class MachineSounds {
    /** A bit more than anyone can hear, so walking around does not cut the sound off. */
    private static final double RANGE = 20;
    private static final Map<BlockPos, Loop> LOOPS = new HashMap<>();

    /** Call every tick while the machine is lit. */
    public static void loop(BlockEntity machine, SoundEvent sound, float pitch) {
        Loop loop = LOOPS.get(machine.getBlockPos());
        if (loop != null && loop.machine == machine && Minecraft.getInstance().getSoundManager().isActive(loop)) {
            loop.pitch(pitch);
        } else if (inRange(machine)) {
            loop = new Loop(machine, sound, pitch);
            LOOPS.put(machine.getBlockPos(), loop);
            Minecraft.getInstance().getSoundManager().play(loop);
        }
    }

    /** Loops that can be heard right now, for tests. */
    public static long playing() {
        return LOOPS.values().stream().filter(Minecraft.getInstance().getSoundManager()::isActive).count();
    }

    private static boolean inRange(BlockEntity machine) {
        var player = Minecraft.getInstance().player;
        return player != null && player.level() == machine.getLevel()
                && machine.getBlockPos().closerToCenterThan(player.position(), RANGE);
    }

    private static class Loop extends AbstractTickableSoundInstance {
        private static final float FADE = 0.25F;

        private final BlockEntity machine;

        Loop(BlockEntity machine, SoundEvent sound, float pitch) {
            super(sound, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.machine = machine;
            this.pitch = pitch;
            looping = true;
            x = machine.getBlockPos().getX() + 0.5;
            y = machine.getBlockPos().getY() + 0.5;
            z = machine.getBlockPos().getZ() + 0.5;
        }

        void pitch(float newPitch) {
            pitch = newPitch;
        }

        @Override
        public void tick() {
            if (!machine.isRemoved() && machine.getBlockState().getValue(BlockStateProperties.LIT) && inRange(machine)) {
                volume = 1;
                return;
            }
            // A short fade, because a hard cut would click.
            volume -= FADE;
            if (volume <= 0) {
                stop();
                LOOPS.remove(machine.getBlockPos(), this);
            }
        }
    }

    private MachineSounds() {
    }
}
