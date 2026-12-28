package biogenic.multiblock;

import biogenic.InfoSource;
import biogenic.Transport;
import biogenic.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.EmptyFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.EmptyItemHandler;
import org.jetbrains.annotations.Nullable;

/** Does all the work of a plant. The walls hold no data. */
public abstract class ControllerBlockEntity extends BlockEntity implements MenuProvider, InfoSource {
    /** Fallback check for changes nobody reports, like a block placed inside the hollow part. */
    private static final int CHECK_INTERVAL = 40;
    private static final int LIT_COOLDOWN = 20;
    private static final int MARKER_TICKS = 200;
    /** Farthest wall from a controller, horizontally. */
    private static final int REACH = 6;

    private static final int AWARD_RANGE = 24;

    private int ticksUntilCheck;
    private int litTicks;
    private boolean formed;
    private boolean paused;
    /** Plants that were complete before stay quiet when their world opens. */
    private boolean fromDisk;
    protected StructureScan structure;
    // Client only.
    @Nullable
    private BlockPos markedProblem;
    private long markedUntil;
    @Nullable
    private BlockPos outlineMin;
    @Nullable
    private BlockPos outlineMax;
    private long outlineUntil;

    protected ControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected abstract StructureScan scan();

    /** Runs every tick while the structure is complete. Returns true if the plant did something. */
    protected abstract boolean work();

    protected abstract void dropContents();

    IItemHandler portItems(boolean output) {
        return EmptyItemHandler.INSTANCE;
    }

    IFluidHandler portGas() {
        return EmptyFluidHandler.INSTANCE;
    }

    IEnergyStorage portEnergy() {
        return new EnergyStorage(0);
    }

    public boolean isFormed() {
        return formed;
    }

    boolean isRunnable() {
        return formed && !paused;
    }

    void requestCheck() {
        ticksUntilCheck = 0;
    }

    void serverTick() {
        if (ticksUntilCheck-- <= 0) {
            ticksUntilCheck = CHECK_INTERVAL;
            check();
        }
        boolean worked = isRunnable() && work();
        if (worked) {
            litTicks = LIT_COOLDOWN;
        } else if (litTicks > 0) {
            litTicks--;
        }
        BlockState state = getBlockState();
        boolean lit = litTicks > 0;
        if (state.getValue(ControllerBlock.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(ControllerBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    private void check() {
        // Half loaded plants wait instead of falling apart.
        paused = !level.hasChunksAt(worldPosition.offset(-REACH, 0, -REACH), worldPosition.offset(REACH, 0, REACH));
        if (paused) {
            return;
        }
        boolean wasFormed = formed;
        StructureScan previous = structure;
        structure = scan();
        formed = structure.problem() == null;
        if (wasFormed && !(formed && structure.ports().equals(previous.ports()))) {
            release(previous.ports());
        }
        if (formed) {
            for (BlockPos pos : structure.ports()) {
                if (level.getBlockEntity(pos) instanceof PortBlockEntity port) {
                    port.setController(this);
                }
            }
        }
        boolean resized = formed && wasFormed
                && !(structure.min().equals(previous.min()) && structure.max().equals(previous.max()));
        if (wasFormed != formed || resized) {
            onFormedChanged();
            if (formed) {
                CompoundTag tag = new CompoundTag();
                tag.put("OutlineMin", NbtUtils.writeBlockPos(structure.min()));
                tag.put("OutlineMax", NbtUtils.writeBlockPos(structure.max()));
                sendToTrackers(tag);
                celebrate(!fromDisk || previous != null);
            }
        }
    }

    private void celebrate(boolean withSound) {
        if (withSound) {
            level.playSound(null, worldPosition, ModSounds.PLANT_COMPLETE.get(), SoundSource.BLOCKS, 1, 1);
        }
        level.getEntitiesOfClass(ServerPlayer.class, new AABB(worldPosition).inflate(AWARD_RANGE)).forEach(this::award);
    }

    /** Advancements for whoever is nearby when the plant is complete. */
    protected abstract void award(ServerPlayer player);

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fromDisk = true;
    }

    protected void onFormedChanged() {
    }

    private void release(List<BlockPos> ports) {
        for (BlockPos pos : ports) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PortBlockEntity port
                    && !isTaken(pos)) {
                port.setController(null);
            }
        }
    }

    /** True if another working plant already uses this port. */
    protected boolean isTaken(BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PortBlockEntity port
                && port.controller() != null && port.controller() != this;
    }

    void dismantle() {
        if (level.isClientSide) {
            return;
        }
        if (formed && structure != null) {
            release(structure.ports());
            formed = false;
            onFormedChanged();
        }
        dropContents();
    }

    /** Where the structure is wrong, null if it is complete or was not checked yet. */
    @Nullable
    public BlockPos problemPos() {
        return structure == null || structure.problem() == null ? null : structure.problem().pos();
    }

    @Override
    public final void addInfo(Consumer<Component> lines) {
        if (formed) {
            addPlantInfo(lines);
        } else if (structure != null && structure.problem() != null) {
            lines.accept(structure.problem().message().copy().withStyle(ChatFormatting.RED));
        }
    }

    protected abstract void addPlantInfo(Consumer<Component> lines);

    /** The part of the contents that a port moves. */
    abstract void addPortInfo(PortBlockEntity port, Consumer<Component> lines);

    void openOrExplain(ServerPlayer player) {
        check();
        if (paused) {
            player.displayClientMessage(StructureScan.message("not_loaded").copy().withStyle(ChatFormatting.RED), true);
        } else if (formed) {
            player.openMenu(this);
        } else {
            StructureScan.Problem problem = structure.problem();
            player.displayClientMessage(problem.message().copy().withStyle(ChatFormatting.RED), true);
            CompoundTag tag = new CompoundTag();
            tag.put("Problem", NbtUtils.writeBlockPos(problem.pos()));
            player.connection.send(ClientboundBlockEntityDataPacket.create(this, (be, registries) -> tag));
        }
    }

    protected void pushEnergy(EnergyBuffer energy) {
        for (PortSide side : portSides(Transport.ENERGY)) {
            if (energy.getEnergyStored() == 0) {
                break;
            }
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, side.pos(), side.side());
            if (target != null && target.canReceive()) {
                int moved = target.receiveEnergy(Math.min(energy.getEnergyStored(), side.port().left()), false);
                energy.extractEnergy(moved, false);
                side.port().use(moved);
            }
        }
    }

    /** Everything next to the ports of one kind, except other ports of this plant. */
    protected List<PortSide> portSides(Transport transport) {
        List<PortSide> sides = new ArrayList<>();
        for (BlockPos pos : structure.ports()) {
            if (level.getBlockEntity(pos) instanceof PortBlockEntity port && port.transport() == transport) {
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = pos.relative(direction);
                    if (level.isLoaded(neighbor) && !structure.ports().contains(neighbor)) {
                        sides.add(new PortSide(port, neighbor, direction.getOpposite()));
                    }
                }
            }
        }
        return sides;
    }

    /** @param pos the block next to the port */
    protected record PortSide(PortBlockEntity port, BlockPos pos, Direction side) {
    }

    // --- Client view ---

    @Nullable
    public BlockPos markedProblem() {
        return level.getGameTime() < markedUntil ? markedProblem : null;
    }

    @Nullable
    public BlockPos outlineMin() {
        return level.getGameTime() < outlineUntil ? outlineMin : null;
    }

    @Nullable
    public BlockPos outlineMax() {
        return outlineMax;
    }

    protected void sendToTrackers(CompoundTag tag) {
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this, (be, registries) -> tag);
            serverLevel.getChunkSource().chunkMap
                    .getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition), false)
                    .forEach(player -> player.connection.send(packet));
        }
    }

    protected void readClientData(CompoundTag tag) {
    }

    protected void writeClientData(CompoundTag tag) {
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeClientData(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        receive(tag);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet,
                             HolderLookup.Provider registries) {
        receive(packet.getTag());
    }

    private void receive(CompoundTag tag) {
        NbtUtils.readBlockPos(tag, "Problem").ifPresent(pos -> {
            markedProblem = pos;
            markedUntil = level.getGameTime() + MARKER_TICKS;
        });
        NbtUtils.readBlockPos(tag, "OutlineMin").ifPresent(pos -> {
            outlineMin = pos;
            outlineMax = NbtUtils.readBlockPos(tag, "OutlineMax").orElse(pos);
            outlineUntil = level.getGameTime() + 40;
            markedProblem = null;
        });
        readClientData(tag);
    }

    // --- Lifecycle ---

    @Override
    public void onLoad() {
        super.onLoad();
        ControllerTracker.add(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ControllerTracker.remove(this);
    }
}
