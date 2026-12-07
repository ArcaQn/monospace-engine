package monospace.gfx;

import monospace.world.block.BlockType;

import java.util.Random;

/**
 * Процедурные текстуры блоков.
 *
 * Файлов текстур в проекте нет, поэтому рисунок строится в памяти по описанию
 * из {@link BlockType}: шум для камня, грунта и травы, шахматка для металла.
 * Текстура создаётся один раз на тип блока и дальше переиспользуется, поэтому
 * повторной загрузки в видеопамять не происходит.
 */
public final class ProceduralTextures {

    private static final int SIZE = 64;

    private ProceduralTextures() {
    }

    public static Texture create(BlockType type) {
        return switch (type.textureStyle()) {
            case NOISE -> noise(type);
            case CHECKER -> checker(type);
            case NONE -> null;
        };
    }

    // Шум: зернистая поверхность. Зерно детерминировано по имени блока,
    // поэтому рисунок одинаков при каждом запуске.
    private static Texture noise(BlockType type) {
        Random random = new Random(type.id() * 31L + type.name().hashCode());
        int grain = Math.max(2, Math.round(type.textureScale()));

        byte[] pixels = new byte[SIZE * SIZE * 4];
        // Промежуточная сетка значений, чтобы зерно было крупнее пикселя.
        float[][] cells = new float[grain][grain];
        for (int y = 0; y < grain; y++) {
            for (int x = 0; x < grain; x++) {
                cells[y][x] = 0.75f + random.nextFloat() * 0.5f;
            }
        }

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float value = cells[y * grain / SIZE][x * grain / SIZE];
                int index = (y * SIZE + x) * 4;
                pixels[index] = clamp(type.red() * value);
                pixels[index + 1] = clamp(type.green() * value);
                pixels[index + 2] = clamp(type.blue() * value);
                pixels[index + 3] = (byte) 255;
            }
        }
        return Texture.fromRgba(SIZE, SIZE, pixels);
    }

    // Шахматка: хорошо показывает резкий блик на металле.
    private static Texture checker(BlockType type) {
        int cells = Math.max(2, Math.round(type.textureScale()));
        int cellSize = Math.max(1, SIZE / cells);

        byte[] pixels = new byte[SIZE * SIZE * 4];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                boolean bright = ((x / cellSize) + (y / cellSize)) % 2 == 0;
                float value = bright ? 1.0f : 0.65f;
                int index = (y * SIZE + x) * 4;
                pixels[index] = clamp(type.red() * value);
                pixels[index + 1] = clamp(type.green() * value);
                pixels[index + 2] = clamp(type.blue() * value);
                pixels[index + 3] = (byte) 255;
            }
        }
        return Texture.fromRgba(SIZE, SIZE, pixels);
    }

    private static byte clamp(float value) {
        int scaled = Math.round(value * 255.0f);
        return (byte) Math.max(0, Math.min(255, scaled));
    }
}
