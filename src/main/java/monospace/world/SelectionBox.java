package monospace.world;

import monospace.world.block.BlockPos;

/**
 * Прямоугольная область блоков, заданная двумя противоположными углами.
 * Границы включительные: блок на maxX/maxY/maxZ тоже входит в выделение.
 */
public record SelectionBox(int minX, int minY, int minZ,
                           int maxX, int maxY, int maxZ) {

    public static SelectionBox of(BlockPos first, BlockPos second) {
        return new SelectionBox(
                Math.min(first.x(), second.x()),
                Math.min(first.y(), second.y()),
                Math.min(first.z(), second.z()),
                Math.max(first.x(), second.x()),
                Math.max(first.y(), second.y()),
                Math.max(first.z(), second.z()));
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public int blockCount() {
        return sizeX() * sizeY() * sizeZ();
    }
}
