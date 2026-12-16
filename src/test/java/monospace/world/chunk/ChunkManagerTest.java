package monospace.world.chunk;

import monospace.world.block.BlockHit;
import monospace.world.block.BlockRaycaster;
import monospace.world.block.BlockType;
import monospace.world.generation.TerrainGenerator;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;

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
        TerrainGenerator generator = new TerrainGenerator(seed);
        return new ChunkManager(generator, structures, SIZE_XZ, SIZE_Y, radiusXZ, radiusY);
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

        WorldGenerator generator = manager.generator();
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
        TerrainGenerator first = new TerrainGenerator(42L);
        TerrainGenerator second = new TerrainGenerator(42L);
        TerrainGenerator other = new TerrainGenerator(43L);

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
    void raycasterHitsGroundBelowCamera() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);

        int surface = manager.generator().surfaceHeight(0, 0);
        // Луч из точки над землёй строго вниз должен попасть в верхний блок колонки.
        BlockHit hit = BlockRaycaster.cast(0.5f, surface + 10.0f, 0.5f, 0, -1, 0, 20.0f, manager);

        assertTrue(hit != null);
        assertEquals(0, hit.x());
        assertEquals(surface, hit.y());
        assertEquals(0, hit.z());
        assertEquals(1, hit.normalY());
        assertEquals(surface + 1, hit.neighbourY());
    }

    @Test
    void raycasterReturnsNullWhenNothingInRange() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);

        // Высоко над землёй и вверх — пусто, дальность маленькая.
        int surface = manager.generator().surfaceHeight(0, 0);
        BlockHit hit = BlockRaycaster.cast(0.5f, surface + 50.0f, 0.5f, 0, 1, 0, 1.0f, manager);
        assertTrue(hit == null);
    }

    @Test
    void loadBudgetSpreadsGenerationAcrossUpdates() {
        ChunkManager manager = new ChunkManager(new TerrainGenerator(1337L), List.of(),
                SIZE_XZ, SIZE_Y, 1, 1, 1);

        manager.update(0, 0, 0);
        assertEquals(1, manager.loadedCount());

        for (int i = 0; i < 26; i++) {
            manager.update(0, 0, 0);
        }
        assertEquals(27, manager.loadedCount());
    }

    @Test
    void setBlockChangesWorldAndMarksChunkDirty() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);
        manager.takeDirty();

        int surface = manager.generator().surfaceHeight(3, 3);
        assertNotEquals(BlockType.AIR, manager.blockAt(3, surface, 3));

        assertTrue(manager.setBlock(3, surface, 3, BlockType.AIR));
        assertEquals(BlockType.AIR, manager.blockAt(3, surface, 3));
        assertFalse(manager.takeDirty().isEmpty());
    }

    @Test
    void setBlockOnBorderMarksNeighbourChunk() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);
        manager.takeDirty();

        int surface = manager.generator().surfaceHeight(SIZE_XZ - 1, 0);
        // Блок на правой границе чанка 0 — соседний чанк тоже должен перестроиться.
        manager.setBlock(SIZE_XZ - 1, surface, 0, BlockType.AIR);

        List<ChunkPos> dirty = manager.takeDirty();
        ChunkPos own = ChunkPos.ofBlock(SIZE_XZ - 1, surface, 0, SIZE_XZ, SIZE_Y);
        ChunkPos neighbour = new ChunkPos(own.x() + 1, own.y(), own.z());

        assertTrue(dirty.contains(own));
        assertTrue(dirty.contains(neighbour));
    }

    @Test
    void blockEditsSurviveChunkUnload() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(0, 0, 0);

        int surface = manager.generator().surfaceHeight(2, 2);
        int worldY = surface + 3;
        assertEquals(BlockType.AIR, manager.blockAt(2, worldY, 2));

        // Игрок ставит блок.
        assertTrue(manager.setBlock(2, worldY, 2, BlockType.STONE));

        // Уходим далеко: чанк выгружается.
        manager.update(SIZE_XZ * 20, 0, 0);
        manager.takeUnloaded();

        // В выгруженном чанке блок всё ещё известен по сохранённым изменениям.
        assertEquals(BlockType.STONE, manager.blockAt(2, worldY, 2));

        // Возвращаемся: чанк генерируется заново, постройка должна остаться.
        manager.update(0, 0, 0);
        assertEquals(BlockType.STONE, manager.blockAt(2, worldY, 2));
    }

    @Test
    void blockEditsWorkInNegativeCoordinates() {
        ChunkManager manager = manager(1337L, 1, 1, List.of());
        manager.update(-5, -5, -5);

        int surface = manager.generator().surfaceHeight(-5, -5);
        int worldY = surface + 2;
        assertEquals(BlockType.AIR, manager.blockAt(-5, worldY, -5));

        assertTrue(manager.setBlock(-5, worldY, -5, BlockType.STONE));
        assertEquals(BlockType.STONE, manager.blockAt(-5, worldY, -5));

        // Уходим и возвращаемся: изменение должно сохраниться.
        manager.update(SIZE_XZ * 20, -5, -5);
        manager.update(-5, -5, -5);
        assertEquals(BlockType.STONE, manager.blockAt(-5, worldY, -5));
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
