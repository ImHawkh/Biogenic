package biogenic.multiblock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Finds the box a controller belongs to. The controller sits in the front wall, everything else is behind or beside it.
 * All possible boxes are compared with summed block counts, so each block is only read once.
 *
 * @param rim       the controller may sit on the outer edge of the front wall
 * @param wall      blocks allowed in the outer layer
 * @param inside    blocks allowed inside
 */
record BoxFinder(int minWidth, int maxWidth, int minHeight, int maxHeight, int minDepth, int maxDepth, boolean rim,
                 Predicate<BlockState> wall, Predicate<BlockState> inside) {
    record Box(BlockPos min, BlockPos max, int depth) {
        int innerVolume() {
            return Math.max(0, max.getX() - min.getX() - 1) * Math.max(0, max.getY() - min.getY() - 1)
                    * Math.max(0, max.getZ() - min.getZ() - 1);
        }

        boolean isWall(BlockPos pos) {
            return pos.getX() == min.getX() || pos.getX() == max.getX() || pos.getY() == min.getY()
                    || pos.getY() == max.getY() || pos.getZ() == min.getZ() || pos.getZ() == max.getZ();
        }
    }

    /**
     * @param complete boxes without a wrong block, biggest first
     * @param closest  the box that needs the fewest changes, for hints
     */
    record Result(List<Box> complete, Box closest) {
    }

    Result find(Level level, BlockPos controller, Direction facing) {
        Direction back = facing.getOpposite();
        Direction right = back.getClockWise();
        int sideReach = maxWidth - 1;
        int heightReach = maxHeight - 1;
        Counter walls = new Counter(2 * sideReach + 1, 2 * heightReach + 1, maxDepth);
        Counter insides = new Counter(2 * sideReach + 1, 2 * heightReach + 1, maxDepth);
        for (int x = 0; x < 2 * sideReach + 1; x++) {
            for (int y = 0; y < 2 * heightReach + 1; y++) {
                for (int z = 0; z < maxDepth; z++) {
                    BlockPos pos = controller.relative(right, x - sideReach).above(y - heightReach).relative(back, z);
                    BlockState state = level.getBlockState(pos);
                    walls.set(x, y, z, pos.equals(controller) || wall.test(state));
                    insides.set(x, y, z, inside.test(state));
                }
            }
        }
        List<Box> complete = new ArrayList<>();
        Box closest = null;
        int bestScore = Integer.MIN_VALUE;
        int edge = rim ? 0 : 1;
        for (int width = minWidth; width <= maxWidth; width++) {
            for (int left = edge; left < width - edge; left++) {
                for (int height = minHeight; height <= maxHeight; height++) {
                    for (int down = edge; down < height - edge; down++) {
                        for (int depth = minDepth; depth <= maxDepth; depth++) {
                            int x = sideReach - left;
                            int y = heightReach - down;
                            int innerCells = Math.max(0, width - 2) * Math.max(0, height - 2) * Math.max(0, depth - 2);
                            int wallCells = width * height * depth - innerCells;
                            int goodWalls = walls.count(x, y, 0, width, height, depth);
                            int goodInside = 0;
                            if (innerCells > 0) {
                                goodWalls -= walls.count(x + 1, y + 1, 1, width - 2, height - 2, depth - 2);
                                goodInside = insides.count(x + 1, y + 1, 1, width - 2, height - 2, depth - 2);
                            }
                            int wrong = wallCells - goodWalls + innerCells - goodInside;
                            // Ties go to a controller in the lower middle.
                            int score = (2 * goodWalls - wrong) * 100 - Math.abs(width - 1 - 2 * left) - down;
                            if (wrong > 0 && score <= bestScore) {
                                continue;
                            }
                            BlockPos corner = controller.relative(right, -left).below(down);
                            BlockPos opposite = corner.relative(right, width - 1).above(height - 1).relative(back, depth - 1);
                            Box box = new Box(BlockPos.min(corner, opposite), BlockPos.max(corner, opposite), depth);
                            if (wrong == 0) {
                                complete.add(box);
                            }
                            if (score > bestScore) {
                                bestScore = score;
                                closest = box;
                            }
                        }
                    }
                }
            }
        }
        complete.sort(Comparator.comparingInt((Box box) -> volume(box)).reversed());
        return new Result(complete, closest);
    }

    private static int volume(Box box) {
        BlockPos size = box.max().subtract(box.min()).offset(1, 1, 1);
        return size.getX() * size.getY() * size.getZ();
    }

    /** Counts matching blocks in any box with eight lookups. */
    private static final class Counter {
        private final int[][][] sums;

        Counter(int sizeX, int sizeY, int sizeZ) {
            sums = new int[sizeX + 1][sizeY + 1][sizeZ + 1];
        }

        /** Has to be called in ascending order. */
        void set(int x, int y, int z, boolean matches) {
            sums[x + 1][y + 1][z + 1] = (matches ? 1 : 0) + sums[x][y + 1][z + 1] + sums[x + 1][y][z + 1]
                    + sums[x + 1][y + 1][z] - sums[x][y][z + 1] - sums[x][y + 1][z] - sums[x + 1][y][z] + sums[x][y][z];
        }

        int count(int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
            int[][] low = sums[x];
            int[][] high = sums[x + sizeX];
            return high[y + sizeY][z + sizeZ] - low[y + sizeY][z + sizeZ] - high[y][z + sizeZ] - high[y + sizeY][z]
                    + low[y][z + sizeZ] + low[y + sizeY][z] + high[y][z] - low[y][z];
        }
    }
}
