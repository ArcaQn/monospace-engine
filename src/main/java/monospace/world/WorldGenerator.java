package monospace.world;

import java.util.Arrays;

/**
 * Генерирует мир по seed.
 *
 * Рельеф строится в два шага:
 * 1. высота колонки получается из шума Перлина (крупный рельеф плюс мелкие неровности);
 * 2. колонка заполняется блоками: сверху трава, ниже грунт, в глубине камень.
 *
 * Класс ничего не знает про рендеринг — на выходе только данные мира.
 */
public final class WorldGenerator {

    private WorldGenerator() {
    }

    /**
     * @param seed          зерно генерации: одинаковый seed даёт одинаковый мир
     * @param sizeX         размер мира по X в блоках
     * @param sizeZ         размер мира по Z в блоках
     * @param maxHeight     максимальная высота колонки в блоках
     * @param amplitude     размах рельефа в блоках
     * @param frequency     частота шума: меньше — плавнее и крупнее формы
     * @param surfaceOffsetY желаемая средняя высота поверхности в мировых координатах
     */
    public static World generate(long seed, int sizeX, int sizeZ, int maxHeight,
                                 float amplitude, float frequency, float surfaceOffsetY) {
        PerlinNoise noise = new PerlinNoise(seed);

        int[] heights = new int[sizeX * sizeZ];
        BlockType[] blocks = new BlockType[sizeX * maxHeight * sizeZ];
        Arrays.fill(blocks, BlockType.AIR);

        // Средняя высота — середина доступного диапазона, чтобы рельеф
        // мог уходить и вверх, и вниз.
        int baseHeight = maxHeight / 2;
        long heightSum = 0;

        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < sizeZ; z++) {
                float value = fractialNoise(noise, x * frequency, z * frequency);
                int height = Math.round(baseHeight + value * amplitude);
                height = Math.max(1, Math.min(maxHeight, height));

                heights[x * sizeZ + z] = height;
                heightSum += height;

                fillColumn(blocks, sizeX, sizeZ, maxHeight, x, z, height);
            }
        }

        // Мир ставим так, чтобы средняя поверхность оказалась на заданной высоте:
        // камера и объекты тогда попадают в предсказуемые координаты.
        float averageHeight = (float) heightSum / (sizeX * sizeZ);
        float originY = surfaceOffsetY - averageHeight;

        return new World(seed, sizeX, sizeZ, maxHeight,
                -sizeX / 2.0f, originY, -sizeZ / 2.0f,
                heights, blocks);
    }

    // Заполняет колонку: трава на поверхности, под ней грунт, глубже камень.
    private static void fillColumn(BlockType[] blocks, int sizeX, int sizeZ, int maxHeight,
                                   int x, int z, int height) {
        for (int y = 0; y < height; y++) {
            BlockType type;
            if (y == height - 1) {
                type = BlockType.GRASS;
            } else if (y >= height - 3) {
                type = BlockType.DIRT;
            } else {
                type = BlockType.STONE;
            }
            blocks[(y * sizeZ + z) * sizeX + x] = type;
        }
    }

    // Две октавы шума: крупные холмы и мелкие неровности поверх них.
    private static float fractialNoise(PerlinNoise noise, float x, float z) {
        float sum = noise.noise(x, z);
        sum += 0.5f * noise.noise(x * 2.0f, z * 2.0f);
        return sum / 1.5f;
    }
}
