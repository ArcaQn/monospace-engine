package monospace.world.block;

import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkPos;
import monospace.world.generation.TerrainGenerator;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки системы блоков: уникальные идентификаторы, доступ по id и имени,
 * параметры освещения и то, что генератор действительно использует разные типы.
 */
class BlockTypeTest {

    @Test
    void idsAreUniqueAndFitIntoByte() {
        Set<Integer> ids = new HashSet<>();
        for (BlockType type : BlockType.values()) {
            assertTrue(type.id() >= 0 && type.id() <= 255, "id out of byte range: " + type.id());
            assertTrue(ids.add(type.id()), "duplicate id: " + type.id());
        }
    }

    @Test
    void lookupByIdAndNameReturnsSameInstance() {
        for (BlockType type : BlockType.values()) {
            assertSame(type, BlockType.byId(type.id()));
            assertSame(type, BlockType.byName(type.name()));
        }
        // Неизвестный id не должен ломать мир — возвращается воздух.
        assertSame(BlockType.AIR, BlockType.byId(250));
        assertSame(BlockType.AIR, BlockType.byName("unknown"));
    }

    @Test
    void onlyAirIsNotSolid() {
        assertFalse(BlockType.AIR.solid());
        for (BlockType type : BlockType.values()) {
            if (type != BlockType.AIR) {
                assertTrue(type.solid(), "block must be solid: " + type.name());
            }
        }
    }

    @Test
    void waterIsRenderedButDoesNotBlockMovement() {
        assertTrue(BlockType.WATER.solid());
        assertTrue(BlockType.WATER.liquid());
        assertFalse(BlockType.WATER.blocking());
        assertTrue(BlockType.SNOW.blocking());
    }

    @Test
    void lightingParametersAreValid() {
        for (BlockType type : BlockType.values()) {
            assertTrue(type.shininess() >= 1.0f, "shininess must be at least 1: " + type.name());
            assertTrue(type.emissiveIntensity() >= 0.0f);
        }
    }

    @Test
    void typesHaveDifferentLightingAndTextures() {
        // Металл должен быть глянцевее песка, кристалл — светиться.
        assertTrue(BlockType.METAL.shininess() > BlockType.SAND.shininess());
        assertTrue(BlockType.CRYSTAL.emissiveIntensity() > 0.0f);
        assertEquals(0.0f, BlockType.SAND.emissiveIntensity(), 1.0e-6f);

        // Текстуры заданы для материалов и отсутствуют у воздуха.
        assertNotNull(BlockType.STONE.texturePath());
        assertNull(BlockType.AIR.texturePath());
    }

    @Test
    void placeholderTextureIsBundled() {
        // Заглушка обязательна: без неё движок не запускается.
        assertNotNull(getClass().getClassLoader()
                .getResource("textures/blocks/placeholder.png"));
    }

    @Test
    void terrainContainsSeveralBlockTypes() {
        TerrainGenerator generator = new TerrainGenerator(1337L);
        // Секция ниже поверхности: там должны встретиться грунт, камень и руды.
        Chunk chunk = new Chunk(new ChunkPos(0, 0, 0), 16, 128);
        generator.generate(chunk);

        Set<BlockType> types = new HashSet<>();
        for (int x = 0; x < chunk.sizeXZ(); x++) {
            for (int z = 0; z < chunk.sizeXZ(); z++) {
                for (int y = 0; y < chunk.sizeY(); y++) {
                    BlockType type = chunk.get(x, y, z);
                    if (type.solid()) {
                        types.add(type);
                    }
                }
            }
        }

        assertTrue(types.contains(BlockType.STONE), "stone must be generated");
        assertTrue(types.size() >= 3, "expected several block types, got " + types);
    }
}
