package biogenic.conveyor;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** One stack on a belt. */
public final class BeltItem {
    public static final StreamCodec<RegistryFriendlyByteBuf, BeltItem> STREAM_CODEC =
            StreamCodec.of(BeltItem::write, BeltItem::read);

    private static int nextId;

    /** Lets clients recognize the stack in the next update. Only unique while the server runs. */
    final int id;
    ItemStack stack;
    int position;
    int lastPosition;
    Side from;
    Side to = Side.FRONT;
    /** Keeps a stack from moving twice when the next belt ticks later. */
    long movedAt = -1;

    BeltItem(ItemStack stack, int position, Side from) {
        this(nextId++, stack, position, from, Side.FRONT);
    }

    private BeltItem(int id, ItemStack stack, int position, Side from, Side to) {
        this.id = id;
        this.stack = stack;
        this.position = position;
        this.lastPosition = position;
        this.from = from;
        this.to = to;
    }

    public int id() {
        return id;
    }

    public ItemStack stack() {
        return stack;
    }

    public int position() {
        return position;
    }

    public Side from() {
        return from;
    }

    public Side to() {
        return to;
    }

    /** Way along the belt from 0 to 1. */
    public float progress(float partialTick) {
        return (lastPosition + (position - lastPosition) * partialTick) / ConveyorBlockEntity.LENGTH;
    }

    BeltItem copy() {
        return new BeltItem(id, stack.copy(), position, from, to);
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put("Item", stack.save(registries));
        tag.putByte("Position", (byte) position);
        tag.putByte("From", (byte) from.ordinal());
        tag.putByte("To", (byte) to.ordinal());
        return tag;
    }

    /** The stack is empty when its mod is gone. */
    static BeltItem load(CompoundTag tag, HolderLookup.Provider registries) {
        return new BeltItem(nextId++, ItemStack.parseOptional(registries, tag.getCompound("Item")),
                Math.clamp(tag.getByte("Position"), 0, ConveyorBlockEntity.LENGTH),
                Side.byIndex(tag.getByte("From")), Side.byIndex(tag.getByte("To")));
    }

    private static void write(RegistryFriendlyByteBuf buffer, BeltItem item) {
        buffer.writeVarInt(item.id);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, item.stack);
        buffer.writeByte(item.position);
        buffer.writeByte(item.from.ordinal() | item.to.ordinal() << 2);
    }

    private static BeltItem read(RegistryFriendlyByteBuf buffer) {
        int id = buffer.readVarInt();
        ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
        int position = buffer.readByte();
        int sides = buffer.readByte();
        return new BeltItem(id, stack, position, Side.byIndex(sides & 3), Side.byIndex(sides >> 2 & 3));
    }
}
