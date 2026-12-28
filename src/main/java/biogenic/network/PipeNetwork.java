package biogenic.network;

import biogenic.FlowMeter;
import biogenic.Transport;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

/**
 * All connected pipes of one kind and size. Other sizes count as receivers, so the smallest pipe on the way sets the
 * limit. Networks store nothing: whatever goes in is handed to the receivers in the same
 * tick, so nothing can get lost when a pipe breaks.
 */
final class PipeNetwork<T> {
    interface Receiver<T> {
        /** Returns the accepted amount. */
        int insert(T handler, int amount, boolean simulate);
    }

    private record Endpoint<T>(BlockPos target, BlockCapabilityCache<T, Direction> cache) {
    }

    private static final Map<ServerLevel, Map<BlockPos, PipeNetwork<?>>> NETWORKS = new HashMap<>();

    private final ServerLevel level;
    private final List<BlockPos> pipes = new ArrayList<>();
    private final List<Endpoint<T>> endpoints = new ArrayList<>();
    private boolean valid = true;
    private boolean busy;
    private int nextEndpoint;
    private final int limit;
    private final FlowMeter meter = new FlowMeter();
    private long lastBiogas = -100;
    private long lastCarbonDioxide = -100;

    private PipeNetwork(ServerLevel level, int limit) {
        this.level = level;
        this.limit = limit;
    }

    @SuppressWarnings("unchecked")
    static <T> PipeNetwork<T> get(ServerLevel level, BlockPos pos, BlockCapability<T, Direction> capability) {
        Map<BlockPos, PipeNetwork<?>> networks = NETWORKS.computeIfAbsent(level, key -> new HashMap<>());
        PipeNetwork<?> known = networks.get(pos);
        // Gas pipes and cables never share a position, so the type always fits.
        return known != null ? (PipeNetwork<T>) known : build(level, pos, capability, networks);
    }

    private static <T> PipeNetwork<T> build(ServerLevel level, BlockPos start, BlockCapability<T, Direction> capability,
                                            Map<BlockPos, PipeNetwork<?>> networks) {
        Block kind = level.getBlockState(start).getBlock();
        int limit = kind instanceof PipeBlock pipe ? pipe.transport().limit(pipe.tier()) : 0;
        PipeNetwork<T> network = new PipeNetwork<>(level, limit);
        Deque<BlockPos> open = new ArrayDeque<>();
        open.add(start.immutable());
        networks.put(start.immutable(), network);
        while (!open.isEmpty()) {
            BlockPos pipe = open.remove();
            network.pipes.add(pipe);
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = pipe.relative(direction);
                // Unloaded neighbors count as receivers. They answer once their chunk is there, and a pipe
                // that loads later drops this network anyway.
                if (!level.isLoaded(neighbor) || !level.getBlockState(neighbor).is(kind)) {
                    network.endpoints.add(new Endpoint<>(neighbor, BlockCapabilityCache.create(capability, level,
                            neighbor, direction.getOpposite(), () -> network.valid, () -> { })));
                } else if (networks.putIfAbsent(neighbor, network) == null) {
                    open.add(neighbor);
                }
            }
        }
        return network;
    }

    /** Lets go of a closed world. */
    static void forget(LevelAccessor level) {
        NETWORKS.remove(level);
    }

    /** Drops the networks at and around a position. They are built again when they are needed. */
    static void invalidate(ServerLevel level, BlockPos pos) {
        Map<BlockPos, PipeNetwork<?>> networks = NETWORKS.get(level);
        if (networks == null) {
            return;
        }
        drop(networks, pos);
        for (Direction direction : Direction.values()) {
            drop(networks, pos.relative(direction));
        }
    }

    private static void drop(Map<BlockPos, PipeNetwork<?>> networks, BlockPos pos) {
        PipeNetwork<?> network = networks.get(pos);
        if (network != null) {
            network.valid = false;
            network.pipes.forEach(networks::remove);
        }
    }

    void sawGas(boolean carbonDioxide) {
        if (carbonDioxide) {
            lastCarbonDioxide = level.getGameTime();
        } else {
            lastBiogas = level.getGameTime();
        }
    }

    /** True if this gas passed during the last second. */
    boolean sees(boolean carbonDioxide) {
        return level.getGameTime() - (carbonDioxide ? lastCarbonDioxide : lastBiogas) <= 20;
    }

    private int limit() {
        return meter.left(level.getGameTime(), limit, 1);
    }

    long movedPerSecond() {
        return meter.perSecond(level.getGameTime());
    }

    /**
     * Hands an amount to the receivers, split as evenly as possible.
     *
     * @param source the block the amount comes from, it never gets anything back
     */
    int distribute(int amount, boolean simulate, @Nullable BlockPos source, Receiver<T> receiver) {
        // A receiver can be a pipe of another mod that pushes straight back into this network.
        if (busy || amount <= 0) {
            return 0;
        }
        busy = true;
        try {
            int budget = Math.min(amount, limit());
            List<T> targets = new ArrayList<>();
            for (int i = 0; i < endpoints.size(); i++) {
                Endpoint<T> endpoint = endpoints.get((nextEndpoint + i) % endpoints.size());
                T handler = endpoint.target().equals(source) ? null : endpoint.cache().getCapability();
                if (handler != null) {
                    targets.add(handler);
                }
            }
            int left = budget;
            if (simulate) {
                for (T target : targets) {
                    left -= receiver.insert(target, left, true);
                    if (left <= 0) {
                        break;
                    }
                }
                return budget - Math.max(left, 0);
            }
            for (int i = 0; i < targets.size() && left > 0; i++) {
                int share = Math.ceilDiv(left, targets.size() - i);
                left -= receiver.insert(targets.get(i), share, false);
            }
            // Second round for receivers that had room for more than an even share.
            for (int i = 0; i < targets.size() && left > 0; i++) {
                left -= receiver.insert(targets.get(i), left, false);
            }
            if (!endpoints.isEmpty()) {
                nextEndpoint = (nextEndpoint + 1) % endpoints.size();
            }
            meter.use(level.getGameTime(), budget - left);
            return budget - left;
        } finally {
            busy = false;
        }
    }

    static BlockCapability<?, Direction> capabilityOf(Transport transport) {
        return transport == Transport.GAS ? Capabilities.FluidHandler.BLOCK : Capabilities.EnergyStorage.BLOCK;
    }
}
