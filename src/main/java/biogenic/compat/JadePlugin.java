package biogenic.compat;

import biogenic.Biogenic;
import biogenic.InfoSource;
import biogenic.conveyor.BeltBlock;
import biogenic.conveyor.CollectorBlock;
import biogenic.conveyor.CollectorBlockEntity;
import biogenic.conveyor.ConveyorBlockEntity;
import biogenic.multiblock.ControllerBlock;
import biogenic.multiblock.ControllerBlockEntity;
import biogenic.multiblock.PortBlock;
import biogenic.multiblock.PortBlockEntity;
import biogenic.network.PipeBlock;
import biogenic.network.PipeBlockEntity;
import biogenic.shredder.ShredderBlock;
import biogenic.shredder.ShredderBlockEntity;
import biogenic.storage.StorageBlock;
import biogenic.storage.StorageBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/** Only loaded when Jade is installed. */
@WailaPlugin
public class JadePlugin implements IWailaPlugin {
    private static final ResourceLocation ID = Biogenic.id("info");
    private static final String LINES = "BiogenicInfo";

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ServerSide.INSTANCE, ControllerBlockEntity.class);
        registration.registerBlockDataProvider(ServerSide.INSTANCE, PortBlockEntity.class);
        registration.registerBlockDataProvider(ServerSide.INSTANCE, PipeBlockEntity.class);
        registration.registerBlockDataProvider(ServerSide.INSTANCE, ConveyorBlockEntity.class);
        registration.registerBlockDataProvider(ServerSide.INSTANCE, CollectorBlockEntity.class);
        registration.registerBlockDataProvider(ServerSide.INSTANCE, ShredderBlockEntity.class);
        registration.registerBlockDataProvider(ServerSide.INSTANCE, StorageBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(ClientSide.INSTANCE, ControllerBlock.class);
        registration.registerBlockComponent(ClientSide.INSTANCE, PortBlock.class);
        registration.registerBlockComponent(ClientSide.INSTANCE, PipeBlock.class);
        registration.registerBlockComponent(ClientSide.INSTANCE, BeltBlock.class);
        registration.registerBlockComponent(ClientSide.INSTANCE, CollectorBlock.class);
        registration.registerBlockComponent(ClientSide.INSTANCE, ShredderBlock.class);
        registration.registerBlockComponent(ClientSide.INSTANCE, StorageBlock.class);
        registration.registerBlockComponent(BarRemover.INSTANCE, PortBlock.class);
        registration.registerBlockComponent(BarRemover.INSTANCE, PipeBlock.class);
        registration.registerBlockComponent(BarRemover.INSTANCE, BeltBlock.class);
        registration.registerBlockComponent(BarRemover.INSTANCE, ShredderBlock.class);
        registration.registerBlockComponent(BarRemover.INSTANCE, StorageBlock.class);
    }

    private enum ServerSide implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof InfoSource source) {
                HolderLookup.Provider registries = accessor.getLevel().registryAccess();
                ListTag lines = new ListTag();
                source.addInfo(line -> lines.add(StringTag.valueOf(Component.Serializer.toJson(line, registries))));
                data.put(LINES, lines);
            }
        }

        @Override
        public ResourceLocation getUid() {
            return ID;
        }
    }

    private enum ClientSide implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            for (Tag line : accessor.getServerData().getList(LINES, Tag.TAG_STRING)) {
                Component text = Component.Serializer.fromJson(line.getAsString(), accessor.getLevel().registryAccess());
                if (text != null) {
                    tooltip.add(text);
                }
            }
        }

        @Override
        public ResourceLocation getUid() {
            return ID;
        }
    }

    /** Takes out the bars Jade adds on its own, our lines say the same and more. */
    private enum BarRemover implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (config.get(ID)) {
                tooltip.remove(JadeIds.UNIVERSAL_ITEM_STORAGE);
                tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE);
                tooltip.remove(JadeIds.UNIVERSAL_ENERGY_STORAGE);
            }
        }

        @Override
        public ResourceLocation getUid() {
            return Biogenic.id("bar_remover");
        }

        // No switch of its own in the Jade settings.
        @Override
        public boolean isRequired() {
            return true;
        }

        // Has to run after everything else.
        @Override
        public int getDefaultPriority() {
            return Integer.MAX_VALUE;
        }
    }
}
