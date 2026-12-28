package biogenic.conveyor;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** A side of a belt, seen in the direction it moves. */
public enum Side {
    BACK, LEFT, FRONT, RIGHT;

    private static final Side[] VALUES = values();

    public static Side byIndex(int index) {
        return VALUES[Math.floorMod(index, VALUES.length)];
    }

    public Direction direction(Direction facing) {
        return switch (this) {
            case BACK -> facing.getOpposite();
            case LEFT -> facing.getCounterClockWise();
            case FRONT -> facing;
            case RIGHT -> facing.getClockWise();
        };
    }

    /** The side of a belt that looks into the given direction, null for up and down. */
    @Nullable
    public static Side of(Direction facing, Direction direction) {
        for (Side side : VALUES) {
            if (side.direction(facing) == direction) {
                return side;
            }
        }
        return null;
    }

    public Component title() {
        return Component.translatable("gui.biogenic.side." + name().toLowerCase(java.util.Locale.ROOT));
    }
}
