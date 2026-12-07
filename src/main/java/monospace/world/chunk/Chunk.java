package monospace.world.chunk;

import monospace.world.block.BlockType;

/**
 * Хранилище блоков одного чанка.
 *
 * Блоки лежат в плоском массиве байтов: тип кодируется номером в BlockType,
 * где AIR = 0, поэтому только что созданный массив уже означает «воздух».
 * Один чанк 16×256×16 занимает 64 КБ.
 *
 * Класс не знает ни про генерацию, ни про рендеринг: только блоки и границы.
 */
public final class Chunk {

    private final ChunkPos pos;
    private final int sizeXZ;
    private final int sizeY;

    private final byte[] blocks;
    // Границы непустых блоков по Y (в локальных координатах): по ним мешер
    // перебирает меньше блоков. -1 означает, что чанк полностью пуст.
    private int minSolidY = -1;
    private int maxSolidY = -1;

    public Chunk(ChunkPos pos, int sizeXZ, int sizeY) {
        this.pos = pos;
        this.sizeXZ = sizeXZ;
        this.sizeY = sizeY;
        this.blocks = new byte[sizeXZ * sizeY * sizeXZ];
    }

    public ChunkPos pos() {
        return pos;
    }

    public int sizeXZ() {
        return sizeXZ;
    }

    public int sizeY() {
        return sizeY;
    }

    public int minSolidY() {
        return minSolidY;
    }

    public int maxSolidY() {
        return maxSolidY;
    }

    public boolean isEmpty() {
        return minSolidY < 0;
    }

    // Мировые координаты нижнего угла чанка.
    public int worldMinX() {
        return pos.x() * sizeXZ;
    }

    public int worldMinY() {
        return pos.y() * sizeY;
    }

    public int worldMinZ() {
        return pos.z() * sizeXZ;
    }

    public BlockType get(int localX, int localY, int localZ) {
        if (localX < 0 || localX >= sizeXZ || localY < 0 || localY >= sizeY
                || localZ < 0 || localZ >= sizeXZ) {
            return BlockType.AIR;
        }
        return BlockType.byId(blocks[index(localX, localY, localZ)]);
    }

    public void set(int localX, int localY, int localZ, BlockType type) {
        if (localX < 0 || localX >= sizeXZ || localY < 0 || localY >= sizeY
                || localZ < 0 || localZ >= sizeXZ) {
            return;
        }
        blocks[index(localX, localY, localZ)] = (byte) type.id();

        if (type.solid()) {
            if (minSolidY < 0 || localY < minSolidY) {
                minSolidY = localY;
            }
            if (localY > maxSolidY) {
                maxSolidY = localY;
            }
        }
    }

    private int index(int localX, int localY, int localZ) {
        return (localY * sizeXZ + localZ) * sizeXZ + localX;
    }
}
