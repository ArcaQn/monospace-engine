package monospace.world.generation;

import monospace.world.block.BlockAccess;
import monospace.world.chunk.Chunk;

/**
 * Базовый генератор мира. Заполняет чанк рельефом и умеет ответить, какой блок
 * находится в произвольной точке — это нужно для коллизий за пределами
 * загруженного радиуса.
 *
 * Генератор не обязан использовать шум или вообще иметь поверхность:
 * это может быть плоский мир, набор платформ или пещер. Всё остальное —
 * чанки, мешер, рендеринг — работает одинаково.
 */
public interface WorldGenerator extends BlockAccess {

    void generate(Chunk chunk);

    /**
     * Верхняя точка поверхности в колонке (x, z) или -1, если понятия
     * поверхности нет. Нужна для выбора точки появления и размещения порталов.
     */
    default int surfaceHeight(int x, int z) {
        return -1;
    }
}
