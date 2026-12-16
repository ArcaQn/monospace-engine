package monospace.world.generation.feature;

import monospace.world.block.BlockAccess;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.generation.Biome;
import monospace.world.generation.BiomeProvider;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;

/**
 * Деревья природного мира. Дерево ставится только на траву, а густота зависит
 * от биома: в лесу их больше, в пустыне и горах почти нет.
 *
 * Дерево целиком помещается в один чанк (с отступом от края), поэтому его не
 * приходится «достраивать» из соседних чанков.
 */
public final class TreeFeature implements WorldStructure {

    private static final int MARGIN = 2;

    private final long seed;
    private final float density;
    private final WorldGenerator generator;

    public TreeFeature(long seed, float density, WorldGenerator generator) {
        this.seed = seed;
        this.density = Math.max(0.0f, density);
        this.generator = generator;
    }

    @Override
    public void generate(Chunk chunk, BlockAccess access) {
        if (density <= 0.0f) {
            return;
        }
        int size = chunk.sizeXZ();

        for (int localX = MARGIN; localX < size - MARGIN; localX++) {
            for (int localZ = MARGIN; localZ < size - MARGIN; localZ++) {
                int localSurface = topSolidLocal(chunk, localX, localZ);
                if (localSurface < 0) {
                    continue;
                }
                BlockType ground = chunk.get(localX, localSurface, localZ);
                if (ground != BlockType.GRASS && ground != BlockType.SNOW) {
                    continue;
                }

                int x = chunk.worldMinX() + localX;
                int z = chunk.worldMinZ() + localZ;
                int surface = chunk.worldMinY() + localSurface;
                float probability = density * biomeMultiplier(x, z, surface);
                if (probability <= 0.0f) {
                    continue;
                }
                int hash = hash(x, z);
                if ((hash & 0xFFFF) / 65535.0f >= probability) {
                    continue;
                }

                int height = 4 + (hash >>> 16) % 3;
                if (localSurface + height + 2 >= chunk.sizeY()) {
                    continue;
                }
                placeTree(chunk, localX, localSurface, localZ, height);
            }
        }
    }

    // Верхний непустой блок колонки. Воду и листву предыдущих деревьев
    // не считаем землёй — они отсеиваются проверкой ground ниже.
    private int topSolidLocal(Chunk chunk, int localX, int localZ) {
        int from = Math.min(chunk.maxSolidY(), chunk.sizeY() - 1);
        int to = Math.max(0, chunk.minSolidY());
        for (int y = from; y >= to; y--) {
            if (chunk.get(localX, y, localZ) != BlockType.AIR) {
                return y;
            }
        }
        return -1;
    }

    private float biomeMultiplier(int x, int z, int ground) {
        if (generator instanceof BiomeProvider provider) {
            Biome biome = provider.biomeAt(x, z, ground);
            return biome.treeDensityMultiplier();
        }
        return 1.0f;
    }

    private void placeTree(Chunk chunk, int localX, int localSurface, int localZ, int height) {
        int size = chunk.sizeXZ();
        int minY = chunk.worldMinY();

        for (int dy = 1; dy <= height; dy++) {
            int ly = localSurface + dy;
            if (ly >= 0 && ly < chunk.sizeY()) {
                chunk.set(localX, ly, localZ, BlockType.WOOD);
            }
        }

        int canopyBase = localSurface + height - 2;
        for (int dy = 0; dy <= 3; dy++) {
            int radius = dy >= 2 ? 1 : 2;
            int ly = canopyBase + dy;
            if (ly < 0 || ly >= chunk.sizeY()) {
                continue;
            }
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int lx = localX + dx;
                    int lz = localZ + dz;
                    if (lx < 0 || lx >= size || lz < 0 || lz >= size) {
                        continue;
                    }
                    if (dx == 0 && dz == 0 && dy < 2) {
                        continue; // ствол
                    }
                    if (chunk.get(lx, ly, lz) == BlockType.AIR) {
                        chunk.set(lx, ly, lz, BlockType.LEAVES);
                    }
                }
            }
        }
    }

    private int hash(int x, int z) {
        long h = seed;
        h = h * 6364136223846793005L + x * 1442695040888963407L;
        h ^= h >>> 29;
        h = h * 6364136223846793005L + z * 1442695040888963407L;
        h ^= h >>> 32;
        return (int) h & 0x7FFFFFFF;
    }
}
