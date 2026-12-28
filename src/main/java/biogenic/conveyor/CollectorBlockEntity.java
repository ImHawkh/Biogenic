package biogenic.conveyor;

import biogenic.Config;
import biogenic.InfoSource;
import biogenic.menu.CollectorMenu;
import biogenic.registry.ModBlockEntities;
import biogenic.registry.ModSounds;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

public class CollectorBlockEntity extends BlockEntity implements InfoSource, MenuProvider {
    private static final int INTERVAL = 5;
    /** Other mods mark items that magnets should leave alone. */
    private static final String KEEP_OUT = "PreventRemoteMovement";

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return index == 0 ? range() : Config.COLLECTOR_RANGE.get();
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return CollectorMenu.DATA_COUNT;
        }
    };

    /** Zero until a player changes it, so a new limit in the config also applies to old collectors. */
    private int chosenRange;
    private final Map<Direction, BlockCapabilityCache<IItemHandler, Direction>> neighbors = new EnumMap<>(Direction.class);

    public CollectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COLLECTOR.get(), pos, state);
    }

    public int range() {
        int limit = Config.COLLECTOR_RANGE.get();
        return chosenRange == 0 ? limit : Math.min(chosenRange, limit);
    }

    public void setRange(int range) {
        chosenRange = Math.clamp(range, 1, Config.COLLECTOR_RANGE.get());
        setChanged();
    }

    @Nullable
    private IItemHandler neighbor(Direction direction) {
        return neighbors.computeIfAbsent(direction, key -> BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK,
                (ServerLevel) level, worldPosition.relative(key), key.getOpposite())).getCapability();
    }

    /** What is below gets everything. Only without it the sides and the top are used. */
    private List<IItemHandler> targets() {
        IItemHandler below = neighbor(Direction.DOWN);
        return below != null ? List.of(below)
                : Stream.of(Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST).map(this::neighbor).filter(Objects::nonNull).toList();
    }

    void serverTick() {
        // Collectors that were placed together do not all search in the same tick.
        if ((level.getGameTime() + worldPosition.asLong()) % INTERVAL != 0 || level.hasNeighborSignal(worldPosition)) {
            return;
        }
        List<IItemHandler> targets = targets();
        if (targets.isEmpty()) {
            return;
        }
        List<ItemEntity> found = level.getEntitiesOfClass(ItemEntity.class, new AABB(worldPosition).inflate(range()),
                item -> item.isAlive() && !item.hasPickUpDelay() && !item.getPersistentData().getBoolean(KEEP_OUT));
        boolean collected = false;
        for (ItemEntity item : found) {
            ItemStack stack = item.getItem();
            ItemStack rest = stack.copy();
            for (IItemHandler target : targets) {
                rest = ItemHandlerHelper.insertItem(target, rest, false);
            }
            if (rest.getCount() == stack.getCount()) {
                continue;
            }
            ((ServerLevel) level).sendParticles(ParticleTypes.POOF, item.getX(), item.getY() + 0.2, item.getZ(), 2, 0.05, 0.05, 0.05, 0);
            collected = true;
            if (rest.isEmpty()) {
                item.discard();
            } else {
                item.setItem(rest);
            }
        }
        if (collected) {
            level.playSound(null, worldPosition, ModSounds.COLLECTOR.get(), SoundSource.BLOCKS, 1, 1);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Range", chosenRange);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        chosenRange = Math.max(0, tag.getInt("Range"));
    }

    @Override
    public void addInfo(Consumer<Component> lines) {
        lines.accept(Component.translatable("gui.biogenic.collector.range", range()));
        if (targets().isEmpty()) {
            lines.accept(InfoSource.info("no_target").copy().withStyle(ChatFormatting.RED));
        } else if (level.hasNeighborSignal(worldPosition)) {
            lines.accept(InfoSource.info("stopped").copy().withStyle(ChatFormatting.RED));
        }
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CollectorMenu(id, data, this);
    }
}
