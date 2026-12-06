package monospace.world.chunk;

import monospace.world.BlockType;
import monospace.world.PerlinNoise;

import java.util.List;

/**
 * Генерация рельефа по мировым координатам.
 *
 * Ключевое свойство: блок в точке (x, y, z) — чистая функция от координат и seed,
 * без учёта границ чанков. Поэтому соседние чанки всегда стыкуются, а порядок
 * загрузки на результат не влияет.
 *
 * Высота поверхности вычисляется по шуму, ограничения по Y нет: выше поверхности
 * блоки отсутствуют, ниже — грунт и камень. Это позволяет строить подземные
 * пространства и парящие структуры, не меняя генератор поверхности.
 */
public final class TerrainGenerator implements BlockAccess {

    private final PerlinNoise noise;
    private final float amplitude;
    private final float frequency;
    private final float surfaceOffsetY;
    private final List<WorldStructure> structures;

    public TerrainGenerator(long seed, float amplitude, float frequency,
                            float surfaceOffsetY, List<WorldStructure> structures) {
        this.noise = new PerlinNoise(seed);
        this.amplitude = amplitude;
        this.frequency = frequency;
        this.surfaceOffsetY = surfaceOffsetY;
        this.structures = structures;
    }

    // Мировая высота поверхности в точке (x, z). Одинакова для всех чанков.
    public int surfaceHeight(int x, int z) {
        float value = fractialNoise(x * frequency, z * frequency);
        return Math.round(surfaceOffsetY + value * amplitude);
    }

    // Заполняет чанк по правилам поверхности, затем отдаёт его структурам.
    public void generate(Chunk chunk) {
        int sizeXZ = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = chunk.worldMinY() + chunk.sizeY() - 1;

        for (int localX = 0; localX < sizeXZ; localX++) {
            for (int localZ = 0; localZ < sizeXZ; localZ++) {
                int worldX = chunk.worldMinX() + localX;
                int worldZ = chunk.worldMinZ() + localZ;
                int surface = surfaceHeight(worldX, worldZ);

                // Заполняем только ту часть колонки, которая попала в чанк:
                // выше поверхности блоков нет, поэтому цикл короткий.
                int from = minY;
                int to = Math.min(surface, maxY);
                for (int worldY = from; worldY <= to; worldY++) {
                    int localY = worldY - minY;
                    chunk.set(localX, localY, localZ, blockTypeAt(surface, worldY));
                }
            }
        }

        // Структуры дописывают блоки поверх рельефа, в том числе за границами чанка.
        for (WorldStructure structure : structures) {
            structure.generate(chunk, this);
        }
    }

    @Override
    public BlockType blockAt(int worldX, int worldY, int worldZ) {
        int surface = surfaceHeight(worldX, worldZ);
        if (worldY > surface) {
            return BlockType.AIR;
        }
        return blockTypeAt(surface, worldY);
    }

    // Тип блока по глубине: трава на поверхности, ниже грунт, глубже камень.
    private static BlockType blockTypeAt(int surface, int worldY) {
        int depth = surface - worldY;
        if (depth == 0) {
            return BlockType.GRASS;
        }
        if (depth <= 2) {
            return BlockType.DIRT;
        }
        return BlockType.STONE;
    }

    // Две октавы шума: крупные холмы и мелкие неровности поверх них.
    private float fractialNoise(float x, float z) {
        float sum = noise.noise(x, z);
        sum += 0.5f * noise.noise(x * 2.0f, z * 2.0f);
        return sum / 1.5f;
    }
}
