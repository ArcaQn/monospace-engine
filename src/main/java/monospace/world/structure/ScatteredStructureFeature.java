package monospace.world.structure;

import monospace.world.block.BlockAccess;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;

import java.util.Map;

/**
 * Разбрасывает копии шаблона по миру детерминированной сеткой.
 *
 * В каждой ячейке spacing × spacing с вероятностью chance появляется копия.
 * Высота берётся по поверхности под нижними блоками структуры, поэтому она
 * стоит на земле. Копии, пересекающие границы чанков, каждая сторона
 * достраивает из того же seed — результат не зависит от порядка загрузки.
 */
public final class ScatteredStructureFeature implements WorldStructure {

    private final StructureTemplate template;
    private final String name;
    private final WorldGenerator generator;
    private final long seed;
    private final int spacing;
    private final float chance;

    public ScatteredStructureFeature(StructureTemplate template, String name,
                                     WorldGenerator generator, long seed,
                                     int spacing, float chance) {
        this.template = template;
        this.name = name;
        this.generator = generator;
        this.seed = seed;
        this.spacing = Math.max(8, spacing);
        this.chance = Math.max(0.0f, Math.min(1.0f, chance));
    }

    @Override
    public void generate(Chunk chunk, BlockAccess access) {
        int minX = chunk.worldMinX();
        int maxX = minX + chunk.sizeXZ() - 1;
        int minZ = chunk.worldMinZ();
        int maxZ = minZ + chunk.sizeXZ() - 1;

        // Ячейки, которые могут задеть чанк с учётом размеров шаблона.
        int firstCellX = Math.floorDiv(minX - template.maxX() - spacing, spacing);
        int lastCellX = Math.floorDiv(maxX - template.minX(), spacing);
        int firstCellZ = Math.floorDiv(minZ - template.maxZ() - spacing, spacing);
        int lastCellZ = Math.floorDiv(maxZ - template.minZ(), spacing);

        for (int cellX = firstCellX; cellX <= lastCellX; cellX++) {
            for (int cellZ = firstCellZ; cellZ <= lastCellZ; cellZ++) {
                if (!shouldPlace(cellX, cellZ)) {
                    continue;
                }
                int originX = cellX * spacing + spacing / 2;
                int originZ = cellZ * spacing + spacing / 2;
                int surface = maxSurface(originX, originZ);
                if (surface == WorldGenerator.NO_SURFACE) {
                    continue;
                }
                int originY = surface + 1 - template.minY();

                for (Map.Entry<BlockPos, BlockType> entry : template.blocks().entrySet()) {
                    BlockPos local = entry.getKey();
                    int worldX = originX + local.x();
                    int worldY = originY + local.y();
                    int worldZ = originZ + local.z();
                    if (worldX < minX || worldX > maxX || worldZ < minZ || worldZ > maxZ
                            || worldY < chunk.worldMinY()
                            || worldY >= chunk.worldMinY() + chunk.sizeY()) {
                        continue;
                    }
                    chunk.set(worldX - chunk.worldMinX(),
                            worldY - chunk.worldMinY(),
                            worldZ - chunk.worldMinZ(),
                            entry.getValue());
                }
            }
        }
    }

    // Позиция считается занятой, если хеш ячейки и мира попал в chance.
    private boolean shouldPlace(int cellX, int cellZ) {
        long hash = seed;
        hash = hash * 6364136223846793005L + name.hashCode();
        hash = hash * 6364136223846793005L + cellX * 1442695040888963407L;
        hash = hash * 6364136223846793005L + cellZ * 1442695040888963407L;
        hash ^= hash >>> 29;
        hash *= 0xbf58476d1ce4e5b9L;
        hash ^= hash >>> 32;
        float value = (hash & 0xFFFFFF) / 16777216.0f;
        return value < chance;
    }

    // Самая высокая поверхность под блоками шаблона, чтобы структура
    // не утонула в склоне. NO_SURFACE означает, что ставить некуда.
    private int maxSurface(int originX, int originZ) {
        int max = WorldGenerator.NO_SURFACE;
        for (BlockPos local : template.blocks().keySet()) {
            int surface = generator.surfaceHeight(originX + local.x(), originZ + local.z());
            if (surface != WorldGenerator.NO_SURFACE) {
                max = Math.max(max, surface);
            }
        }
        return max;
    }
}
