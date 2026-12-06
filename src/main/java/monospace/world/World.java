package monospace.world;

/**
 * Результат генерации: сетка блоков и карта высот.
 *
 * Мир хранится одним массивом блоков, без чанков и подгрузки — это первый этап.
 * Класс не знает ни про OpenGL, ни про сцену: только данные и доступ к ним.
 */
public final class World {

    private final long seed;
    private final int sizeX;
    private final int sizeZ;
    private final int maxHeight;

    // Мировые координаты блока (0, 0, 0): мир ставится так, чтобы его центр
    // оказался в начале координат сцены.
    private final float originX;
    private final float originY;
    private final float originZ;

    // Высота колонки (число блоков) для каждой позиции [x * sizeZ + z].
    private final int[] heights;
    // Блоки: индекс [(y * sizeZ + z) * sizeX + x].
    private final BlockType[] blocks;

    World(long seed, int sizeX, int sizeZ, int maxHeight,
          float originX, float originY, float originZ,
          int[] heights, BlockType[] blocks) {
        this.seed = seed;
        this.sizeX = sizeX;
        this.sizeZ = sizeZ;
        this.maxHeight = maxHeight;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.heights = heights;
        this.blocks = blocks;
    }

    public long seed() {
        return seed;
    }

    public int sizeX() {
        return sizeX;
    }

    public int sizeZ() {
        return sizeZ;
    }

    public int maxHeight() {
        return maxHeight;
    }

    public float originX() {
        return originX;
    }

    public float originY() {
        return originY;
    }

    public float originZ() {
        return originZ;
    }

    // Высота колонки в блоках. За пределами мира — ноль (пустота).
    public int heightAt(int x, int z) {
        if (x < 0 || x >= sizeX || z < 0 || z >= sizeZ) {
            return 0;
        }
        return heights[x * sizeZ + z];
    }

    // Тип блока в сетке. За пределами мира возвращается AIR: так соседние
    // грани на краю мира считаются открытыми.
    public BlockType blockAt(int x, int y, int z) {
        if (x < 0 || x >= sizeX || z < 0 || z >= sizeZ || y < 0 || y >= maxHeight) {
            return BlockType.AIR;
        }
        return blocks[(y * sizeZ + z) * sizeX + x];
    }

    // Мировая высота поверхности в произвольной точке мира.
    // Нужна, чтобы поставить объект на рельеф.
    public float surfaceY(float worldX, float worldZ) {
        int x = (int) Math.floor(worldX - originX);
        int z = (int) Math.floor(worldZ - originZ);
        return originY + heightAt(x, z);
    }

    // Количество непустых блоков — для отчёта о генерации.
    public int blockCount() {
        int count = 0;
        for (BlockType block : blocks) {
            if (block.solid()) {
                count++;
            }
        }
        return count;
    }
}
