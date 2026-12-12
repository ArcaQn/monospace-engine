package monospace.world.generation;

import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;

/**
 * Лиминальный мир Dream: бесконечная тёмная плита, светящиеся швы, редкие
 * столбы и парящие плиты. Рельефа в обычном смысле нет — есть пол и объекты
 * над ним. Это отдельный алгоритм, а не параметры природного генератора.
 */
public final class LiminalGenerator implements WorldGenerator {

    private final int floorY;
    private final int floorThickness;
    private final int pillarSpacing;
    private final int pillarHeight;
    private final int slabSpacing;

    public LiminalGenerator(int floorY, int floorThickness, int pillarSpacing,
                            int pillarHeight, int slabSpacing) {
        this.floorY = floorY;
        this.floorThickness = Math.max(1, floorThickness);
        this.pillarSpacing = Math.max(8, pillarSpacing);
        this.pillarHeight = Math.max(2, pillarHeight);
        this.slabSpacing = Math.max(16, slabSpacing);
    }

    @Override
    public int surfaceHeight(int x, int z) {
        return floorY + floorThickness - 1;
    }

    @Override
    public void generate(Chunk chunk) {
        int sizeXZ = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = chunk.worldMinY() + chunk.sizeY() - 1;
        int floorTop = surfaceHeight(0, 0);

        for (int localX = 0; localX < sizeXZ; localX++) {
            for (int localZ = 0; localZ < sizeXZ; localZ++) {
                int x = chunk.worldMinX() + localX;
                int z = chunk.worldMinZ() + localZ;

                // Пол занимает несколько слоёв; верхний слой образует светящуюся сетку.
                for (int y = floorY; y <= floorTop; y++) {
                    if (y < minY || y > maxY) {
                        continue;
                    }
                    int localY = y - minY;
                    BlockType type = y == floorTop ? floorTopBlock(x, z) : BlockType.DREAM_STONE;
                    chunk.set(localX, localY, localZ, type);
                }

                // Всё, что выше пола, — столбы и парящие плиты.
                int featureTop = Math.min(maxY, floorTop + pillarHeight + 24);
                for (int y = Math.max(minY, floorTop + 1); y <= featureTop; y++) {
                    BlockType type = featureBlockAt(x, y, z);
                    if (type != BlockType.AIR) {
                        chunk.set(localX, y - minY, localZ, type);
                    }
                }
            }
        }
    }

    @Override
    public BlockType blockAt(int x, int y, int z) {
        int floorTop = surfaceHeight(x, z);
        if (y >= floorY && y <= floorTop) {
            return y == floorTop ? floorTopBlock(x, z) : BlockType.DREAM_STONE;
        }
        return featureBlockAt(x, y, z);
    }

    private BlockType floorTopBlock(int x, int z) {
        // Каждые 16 блоков — светящийся шов. Он же помогает ориентироваться в мире.
        return (Math.floorMod(x, 16) == 0 || Math.floorMod(z, 16) == 0)
                ? BlockType.DREAM_CRYSTAL : BlockType.DREAM_STONE;
    }

    private BlockType featureBlockAt(int x, int y, int z) {
        // Столбы стоят в центре ячеек сетки. Высота детерминирована координатами.
        int cellX = Math.floorDiv(x, pillarSpacing);
        int cellZ = Math.floorDiv(z, pillarSpacing);
        int centerX = cellX * pillarSpacing + pillarSpacing / 2;
        int centerZ = cellZ * pillarSpacing + pillarSpacing / 2;
        if (x == centerX && z == centerZ && !(cellX == 0 && cellZ == 0)) {
            int height = 5 + Math.floorMod(hash(cellX, cellZ), pillarHeight);
            if (y > surfaceHeight(x, z) && y <= surfaceHeight(x, z) + height) {
                return (y % 3 == 0) ? BlockType.DREAM_CRYSTAL : BlockType.DREAM_STONE;
            }
        }

        // Парящие плиты 5x5 на высоте, зависящей от ячейки.
        int slabX = Math.floorDiv(x, slabSpacing);
        int slabZ = Math.floorDiv(z, slabSpacing);
        int slabCenterX = slabX * slabSpacing + slabSpacing / 2;
        int slabCenterZ = slabZ * slabSpacing + slabSpacing / 2;
        if (Math.abs(x - slabCenterX) <= 2 && Math.abs(z - slabCenterZ) <= 2) {
            int slabY = surfaceHeight(x, z) + 10 + Math.floorMod(hash(slabX, slabZ), 14);
            if (y == slabY || y == slabY + 1) {
                boolean edge = Math.abs(x - slabCenterX) == 2 || Math.abs(z - slabCenterZ) == 2;
                return edge ? BlockType.DREAM_CRYSTAL : BlockType.DREAM_STONE;
            }
        }

        return BlockType.AIR;
    }

    private static int hash(int x, int z) {
        return (x * 73856093 ^ z * 19349663) & 0x7fffffff;
    }
}
