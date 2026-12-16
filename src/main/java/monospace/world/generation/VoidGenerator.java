package monospace.world.generation;

import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;

/**
 * Мир парящих островов: между платформами нет земли, только пустота.
 * Острова расположены по сетке и детерминированно смещаются по высоте.
 * Центральная платформа всегда существует — на ней появляется игрок.
 */
public final class VoidGenerator implements WorldGenerator {

    private final int platformY;
    private final int spacing;
    private final int radius;

    public VoidGenerator(int platformY, int spacing, int radius) {
        this.platformY = platformY;
        this.spacing = Math.max(24, spacing);
        this.radius = Math.max(2, radius);
    }

    @Override
    public int surfaceHeight(int x, int z) {
        Platform platform = platformAt(x, z);
        return platform == null ? NO_SURFACE : platform.topY - 1;
    }

    @Override
    public void generate(Chunk chunk) {
        int sizeXZ = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = chunk.worldMinY() + chunk.sizeY() - 1;

        for (int localX = 0; localX < sizeXZ; localX++) {
            for (int localZ = 0; localZ < sizeXZ; localZ++) {
                int x = chunk.worldMinX() + localX;
                int z = chunk.worldMinZ() + localZ;
                Platform platform = platformAt(x, z);
                if (platform == null) {
                    continue;
                }
                for (int y = platform.topY - 1; y >= platform.topY - 2; y--) {
                    if (y < minY || y > maxY) {
                        continue;
                    }
                    BlockType type = (y == platform.topY - 1 && platform.edge)
                            ? BlockType.DREAM_CRYSTAL : BlockType.DREAM_STONE;
                    chunk.set(localX, y - minY, localZ, type);
                }
            }
        }
    }

    @Override
    public BlockType blockAt(int x, int y, int z) {
        Platform platform = platformAt(x, z);
        if (platform == null) {
            return BlockType.AIR;
        }
        if (y == platform.topY - 1 || y == platform.topY - 2) {
            return (y == platform.topY - 1 && platform.edge)
                    ? BlockType.DREAM_CRYSTAL : BlockType.DREAM_STONE;
        }
        return BlockType.AIR;
    }

    // Остров определяется ячейкой сетки; крайние клетки круга помечены,
    // чтобы получить светящуюся кромку.
    private Platform platformAt(int x, int z) {
        int cellX = Math.floorDiv(x, spacing);
        int cellZ = Math.floorDiv(z, spacing);
        // Центры платформ совпадают с узлами сетки. Так центральная платформа
        // находится в (0,0), где появляется игрок и стоит портал.
        int centerX = cellX * spacing;
        int centerZ = cellZ * spacing;
        int dx = x - centerX;
        int dz = z - centerZ;
        int distanceSq = dx * dx + dz * dz;
        int maxSq = radius * radius;
        if (distanceSq > maxSq) {
            return null;
        }
        // Центральная платформа обязательна; остальные появляются по хешу.
        int hash = hash(cellX, cellZ);
        if (!(cellX == 0 && cellZ == 0) && (hash % 5 == 0)) {
            return null;
        }
        int topY = platformY + Math.floorMod(hash, 7);
        boolean edge = distanceSq >= (radius - 1) * (radius - 1);
        return new Platform(topY, edge);
    }

    private static int hash(int x, int z) {
        int h = (x * 73856093) ^ (z * 19349663);
        return h & 0x7fffffff;
    }

    private record Platform(int topY, boolean edge) {
    }
}
