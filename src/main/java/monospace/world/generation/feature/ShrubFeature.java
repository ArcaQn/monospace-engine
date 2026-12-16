package monospace.world.generation.feature;

import monospace.world.block.BlockAccess;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.generation.BiomeProvider;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;

/**
 * Кустарники: небольшие пятна листвы на траве. Густота тоже зависит от биома.
 */
public final class ShrubFeature implements WorldStructure {

    private final long seed;
    private final float density;
    private final WorldGenerator generator;

    public ShrubFeature(long seed, float density, WorldGenerator generator) {
        this.seed = seed;
        this.density = Math.max(0.0f, density);
        this.generator = generator;
    }

    @Override
    public void generate(Chunk chunk, BlockAccess access) {
        int size = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = minY + chunk.sizeY() - 1;

        for (int localX = 1; localX < size - 1; localX++) {
            for (int localZ = 1; localZ < size - 1; localZ++) {
                int x = chunk.worldMinX() + localX;
                int z = chunk.worldMinZ() + localZ;
                int surface = generator.surfaceHeight(x, z);
                if (surface < minY || surface >= maxY) {
                    continue;
                }
                int localSurface = surface - minY;
                BlockType ground = chunk.get(localX, localSurface, localZ);
                if (ground != BlockType.GRASS && ground != BlockType.SNOW) {
                    continue;
                }
                float multiplier = generator instanceof BiomeProvider provider
                        ? provider.biomeAt(x, z).shrubDensityMultiplier() : 1.0f;
                if ((hash(x, z) & 0xFFFF) / 65535.0f >= density * multiplier) {
                    continue;
                }
                int height = 1 + (hash(x, z) >>> 16) % 2;
                for (int dy = 1; dy <= height; dy++) {
                    int ly = localSurface + dy;
                    if (ly < chunk.sizeY() && chunk.get(localX, ly, localZ) == BlockType.AIR) {
                        chunk.set(localX, ly, localZ, BlockType.LEAVES);
                    }
                }
            }
        }
    }

    private int hash(int x, int z) {
        long h = seed ^ (x * 73856093L) ^ (z * 19349663L);
        h ^= h >>> 30;
        h *= 0xbf58476d1ce4e5b9L;
        h ^= h >>> 27;
        return (int) h & 0x7FFFFFFF;
    }
}
