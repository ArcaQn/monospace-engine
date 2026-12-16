package monospace.world.generation;

import java.util.Random;

/**
 * Двумерный шум Перлина.
 *
 * Таблица перестановок строится из seed: одинаковый seed даёт одинаковый шум,
 * поэтому мир при одном и том же значении всегда получается одним и тем же.
 * Шум возвращает значение примерно в диапазоне [-1..1] и используется как
 * «высота» рельефа.
 */
public final class PerlinNoise {

    // Таблица перестановок, продублированная до 512 элементов: так индексы
    // вида permutation[x + 1] не выходят за пределы массива.
    private final int[] permutation = new int[512];

    public PerlinNoise(long seed) {
        int[] table = new int[256];
        for (int i = 0; i < 256; i++) {
            table[i] = i;
        }

        // Перемешивание Фишера—Йетса на seeded-генераторе: детерминированно,
        // но выглядит случайно.
        Random random = new Random(seed);
        for (int i = 255; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = table[i];
            table[i] = table[j];
            table[j] = swap;
        }

        for (int i = 0; i < 512; i++) {
            permutation[i] = table[i & 255];
        }
    }

    // Шум в точке (x, y). Координаты не целые: обычно это позиция блока,
    // умноженная на частоту.
    public float noise(float x, float y) {
        int xi = (int) Math.floor(x) & 255;
        int yi = (int) Math.floor(y) & 255;

        float xf = x - (float) Math.floor(x);
        float yf = y - (float) Math.floor(y);

        // Сглаженные веса: без них на границах клеток шума видны прямые линии.
        float u = fade(xf);
        float v = fade(yf);

        // Четыре угла клетки шума.
        int aa = permutation[permutation[xi] + yi];
        int ab = permutation[permutation[xi] + yi + 1];
        int ba = permutation[permutation[xi + 1] + yi];
        int bb = permutation[permutation[xi + 1] + yi + 1];

        float lower = lerp(grad(aa, xf, yf), grad(ba, xf - 1.0f, yf), u);
        float upper = lerp(grad(ab, xf, yf - 1.0f), grad(bb, xf - 1.0f, yf - 1.0f), u);
        return lerp(lower, upper, v);
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6.0f - 15.0f) + 10.0f);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    // Восемь направлений градиента — стандартный набор для 2D-шума Перлина.
    private static float grad(int hash, float x, float y) {
        return switch (hash & 7) {
            case 0 -> x + y;
            case 1 -> x - y;
            case 2 -> -x + y;
            case 3 -> -x - y;
            case 4 -> x;
            case 5 -> -x;
            case 6 -> y;
            default -> -y;
        };
    }
}
