package biogenic.conveyor;

import biogenic.Biogenic;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Tells clients what lies on a belt. Only sent when something was added, removed or held back. */
public record BeltUpdate(BlockPos pos, boolean held, boolean blocked, List<BeltItem> items) implements CustomPacketPayload {
    public static final Type<BeltUpdate> TYPE = new Type<>(Biogenic.id("belt"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BeltUpdate> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, BeltUpdate::pos,
            ByteBufCodecs.BOOL, BeltUpdate::held,
            ByteBufCodecs.BOOL, BeltUpdate::blocked,
            BeltItem.STREAM_CODEC.apply(ByteBufCodecs.list(ConveyorBlockEntity.CAPACITY)), BeltUpdate::items,
            BeltUpdate::new);

    private static final Set<ConveyorBlockEntity> CHANGED = new LinkedHashSet<>();

    static void queue(ConveyorBlockEntity belt) {
        CHANGED.add(belt);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, (update, context) -> {
            if (context.player().level().getBlockEntity(update.pos()) instanceof ConveyorBlockEntity belt) {
                belt.apply(update);
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    @EventBusSubscriber(modid = Biogenic.MOD_ID)
    static final class Sender {
        // Sent together at the end of the tick, so a stack never vanishes between two belts.
        @SubscribeEvent
        static void afterTick(ServerTickEvent.Post event) {
            for (ConveyorBlockEntity belt : CHANGED) {
                if (!belt.isRemoved() && belt.getLevel() instanceof ServerLevel level) {
                    PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(belt.getBlockPos()), belt.update());
                }
            }
            CHANGED.clear();
        }

        @SubscribeEvent
        static void stopped(ServerStoppedEvent event) {
            CHANGED.clear();
        }

        private Sender() {
        }
    }
}
