package monospace.world.generation;

import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkPos;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки ландшафта: детерминированность, непрерывность, вода на уровне
 * моря, снег в холодных/высоких местах и разнообразие биомов.
 */
class TerrainGeneratorTest {

    @Test
    void sameSeedProducesSameWorld() {
        TerrainGenerator first = new TerrainGenerator(1337L);
        TerrainGenerator second = new TerrainGenerator(1337L);

        for (int x = -80; x <= 80; x += 7) {
            for (int z = -80; z <= 80; z += 7) {
                assertEquals(first.surfaceHeight(x, z), second.surfaceHeight(x, z));
                assertEquals(first.biomeAt(x, z), second.biomeAt(x, z));
            }
        }
    }

    @Test
    void heightHasNoSharpOneBlockSteps() {
        TerrainGenerator generator = new TerrainGenerator(1337L);
        int maxDelta = 0;

        for (int x = -64; x <= 64; x++) {
            for (int z = -64; z <= 64; z++) {
                int height = generator.surfaceHeight(x, z);
                maxDelta = Math.max(maxDelta,
                        Math.abs(height - generator.surfaceHeight(x + 1, z)));
                maxDelta = Math.max(maxDelta,
                        Math.abs(height - generator.surfaceHeight(x, z + 1)));
            }
        }

        assertTrue(maxDelta <= 3, "height changes too sharply: " + maxDelta);
    }

    @Test
    void chunkBordersAreSeamless() {
        TerrainGenerator generator = new TerrainGenerator(1337L);
        Chunk left = new Chunk(new ChunkPos(0, 0, 0), 16, 128);
        Chunk right = new Chunk(new ChunkPos(1, 0, 0), 16, 128);
        generator.generate(left);
        generator.generate(right);

        for (int y = 0; y < 128; y++) {
            for (int z = 0; z < 16; z++) {
                assertEquals(generator.blockAt(16, y, z), right.get(0, y, z));
                assertEquals(generator.blockAt(15, y, z), left.get(15, y, z));
            }
        }
    }

    @Test
    void waterIsAtSeaLevelAndNotAboveIt() {
        TerrainGenerator generator = new TerrainGenerator(1337L);
        int seaLevel = generator.seaLevel();
        boolean foundWater = false;

        for (int x = -128; x <= 128 && !foundWater; x += 4) {
            for (int z = -128; z <= 128; z += 4) {
                if (generator.surfaceHeight(x, z) < seaLevel) {
                    assertEquals(BlockType.WATER, generator.blockAt(x, seaLevel, z));
                    assertTrue(generator.blockAt(x, seaLevel + 1, z) == BlockType.AIR
                                    || generator.surfaceHeight(x, z) >= seaLevel + 1,
                            "water above sea level");
                    foundWater = true;
                    break;
                }
            }
        }
        assertTrue(foundWater, "no water found");
    }

    @Test
    void biomesAndSnowArePresentOverLargeArea() {
        TerrainGenerator generator = new TerrainGenerator(2024L);
        Set<Biome> biomes = EnumSet.noneOf(Biome.class);
        boolean snow = false;

        for (int x = -256; x <= 256; x += 8) {
            for (int z = -256; z <= 256; z += 8) {
                Biome biome = generator.biomeAt(x, z);
                biomes.add(biome);
                int surface = generator.surfaceHeight(x, z);
                if (surface >= generator.seaLevel()) {
                    if (generator.blockAt(x, surface, z) == BlockType.SNOW) {
                        snow = true;
                    }
                }
            }
        }

        assertTrue(biomes.size() >= 5, "too few biomes: " + biomes);
        assertTrue(snow, "snow was not generated");
    }
}
