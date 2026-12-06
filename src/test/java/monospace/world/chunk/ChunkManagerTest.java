package monospace.world.chunk;

import monospace.world.BlockType;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки системы чанков: подгрузка, выгрузка, отрицательные координаты,
 * стыки соседних чанков, отсутствие повторной генерации и структуры,
 * пересекающие границы чанков.
 *
 * Тесты не требуют OpenGL: работают только с данными мира.
 */
class ChunkManagerTest {

    private static final int SIZE_XZ = 16;
    private static final int SIZE_Y = 256;

    private static ChunkManager manager(long seed, int radiusXZ, int radiusY, List<WorldStructure> structures) {
        TerrainGenerator generator = new TerrainGenerator(seed, 4.0f, 0.06f, -3.5f, structures);
        return new ChunkManager(generator, SIZE_XZ, SIZE_Y, radiusXZ, radiusY);
    }

    @Test
    void loadsThreeByThreeChunks() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);

        // Радиус 1 — это 3 чанка по каждой оси: 3 * 3 * 3 = 27.
        assertEquals(27, manager.loadedCount());
        assertEquals(27, manager.takeLoaded().size());
    }

    @Test
    void doesNotRegenerateChunksInsideSameChunk() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);
        manager.takeLoaded();

        // Камера сдвинулась, но осталась в том же чанке — генерации быть не должно.
        manager.update(3, 5, 7);
        assertTrue(manager.takeLoaded().isEmpty());
    }

    @Test
    void loadsNewChunksAfterCrossingBoundary() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);
        manager.takeLoaded();

        manager.update(SIZE_XZ, 0, 0);
        List<Chunk> loaded = manager.takeLoaded();

        // Перешли на чанк правее: появились новые чанки, а всего их по-прежнему 27.
        assertFalse(loaded.isEmpty());
        assertEquals(27, manager.loadedCount());
    }

    @Test
    void unloadsChunksFarFromCamera() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);
        manager.takeUnloaded();

        manager.update(SIZE_XZ * 10, 0, 0);
        assertFalse(manager.takeUnloaded().isEmpty());
        assertEquals(27, manager.loadedCount());
    }

    @Test
    void supportsNegativeCoordinates() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(-5, -5, -5);

        assertEquals(27, manager.loadedCount());
        // Отрицательные координаты должны попадать в отрицательные чанки, а не в нулевой.
        assertEquals(-1, ChunkPos.ofBlock(-5, -5, -5, SIZE_XZ, SIZE_Y).x());
        assertEquals(-1, ChunkPos.ofBlock(-5, -5, -5, SIZE_XZ, SIZE_Y).y());
        assertEquals(-1, ChunkPos.ofBlock(-5, -5, -5, SIZE_XZ, SIZE_Y).z());
    }

    @Test
    void hasNoSeamAtChunkBorder() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);

        TerrainGenerator generator = manager.generator();
        // Граница чанков проходит между x = 15 и x = 16.
        for (int y = -10; y <= 10; y++) {
            for (int z = -4; z <= 4; z++) {
                assertEquals(generator.blockAt(15, y, z), manager.blockAt(15, y, z));
                assertEquals(generator.blockAt(16, y, z), manager.blockAt(16, y, z));
            }
        }
    }

    @Test
    void generatorIsDeterministic() {
        TerrainGenerator first = new TerrainGenerator(42L, 4.0f, 0.06f, -3.5f, List.of());
        TerrainGenerator second = new TerrainGenerator(42L, 4.0f, 0.06f, -3.5f, List.of());
        TerrainGenerator other = new TerrainGenerator(43L, 4.0f, 0.06f, -3.5f, List.of());

        boolean differsFromOtherSeed = false;
        for (int x = -30; x <= 30; x++) {
            for (int z = -30; z <= 30; z++) {
                assertEquals(first.surfaceHeight(x, z), second.surfaceHeight(x, z));
                if (first.surfaceHeight(x, z) != other.surfaceHeight(x, z)) {
                    differsFromOtherSeed = true;
                }
            }
        }
        assertTrue(differsFromOtherSeed);
    }

    @Test
    void structureCanCrossChunkBorder() {
        // Структура ставит блоки по мировым координатам: часть попадает в чанк 0,
        // часть — в чанк 1, то есть структура пересекает границу.
        WorldStructure wall = (chunk, base) -> {
            for (int worldX = 15; worldX <= 16; worldX++) {
                for (int worldY = 100; worldY <= 101; worldY++) {
                    int localX = worldX - chunk.worldMinX();
                    int localY = worldY - chunk.worldMinY();
                    int localZ = 0 - chunk.worldMinZ();
                    if (localX >= 0 && localX < chunk.sizeXZ()) {
                        chunk.set(localX, localY, localZ, BlockType.STONE);
                    }
                }
            }
        };

        ChunkManager manager = manager(1337L, 1, 1, List.of(wall));
        manager.update(0, 0, 0);

        assertEquals(BlockType.STONE, manager.blockAt(15, 100, 0));
        assertEquals(BlockType.STONE, manager.blockAt(16, 100, 0));
        assertNotEquals(
                ChunkPos.ofBlock(15, 100, 0, SIZE_XZ, SIZE_Y),
                ChunkPos.ofBlock(16, 100, 0, SIZE_XZ, SIZE_Y));
    }
}
