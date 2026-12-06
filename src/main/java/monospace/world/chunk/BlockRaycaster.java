package monospace.world.chunk;

import monospace.world.BlockType;

/**
 * Трассировка луча по трёхмерной сетке блоков (алгоритм Amanatides & Woo).
 *
 * Луч идёт по клеткам и останавливается на первом непустом блоке. В отличие от
 * перебора с мелким шагом, алгоритм не пропускает углы и не зависит от размера
 * шага: он вычисляет, на какой границе клетки луч окажется раньше.
 */
public final class BlockRaycaster {

    // Ограничение на число шагов: защита от бесконечного цикла при вырожденном луче.
    private static final int MAX_STEPS = 1024;

    private BlockRaycaster() {
    }

    /**
     * @param origin      начало луча (позиция камеры)
     * @param direction   направление взгляда, должен быть нормализован
     * @param maxDistance предел дальности в блоках
     * @param access      доступ к блокам мира
     * @return попадание или null, если в пределах дальности ничего нет
     */
    public static BlockHit cast(float originX, float originY, float originZ,
                                float directionX, float directionY, float directionZ,
                                float maxDistance, BlockAccess access) {
        int x = (int) Math.floor(originX);
        int y = (int) Math.floor(originY);
        int z = (int) Math.floor(originZ);

        int stepX = Integer.signum(Float.compare(directionX, 0.0f));
        int stepY = Integer.signum(Float.compare(directionY, 0.0f));
        int stepZ = Integer.signum(Float.compare(directionZ, 0.0f));

        // Расстояние вдоль луча до следующей границы по каждой оси и шаг между
        // такими границами. Бесконечность означает, что по этой оси луч не идёт.
        float deltaX = stepX == 0 ? Float.POSITIVE_INFINITY : Math.abs(1.0f / directionX);
        float deltaY = stepY == 0 ? Float.POSITIVE_INFINITY : Math.abs(1.0f / directionY);
        float deltaZ = stepZ == 0 ? Float.POSITIVE_INFINITY : Math.abs(1.0f / directionZ);

        float maxX = stepX == 0 ? Float.POSITIVE_INFINITY
                : ((stepX > 0 ? x + 1 : x) - originX) / directionX;
        float maxY = stepY == 0 ? Float.POSITIVE_INFINITY
                : ((stepY > 0 ? y + 1 : y) - originY) / directionY;
        float maxZ = stepZ == 0 ? Float.POSITIVE_INFINITY
                : ((stepZ > 0 ? z + 1 : z) - originZ) / directionZ;

        // Нормаль грани, через которую луч вошёл в текущую клетку.
        int normalX = 0;
        int normalY = 0;
        int normalZ = 0;
        float distance = 0.0f;

        for (int step = 0; step < MAX_STEPS && distance <= maxDistance; step++) {
            if (access.blockAt(x, y, z).solid()) {
                return new BlockHit(x, y, z, normalX, normalY, normalZ);
            }

            // Переходим в соседнюю клетку по той оси, где граница ближе.
            if (maxX <= maxY && maxX <= maxZ) {
                x += stepX;
                distance = maxX;
                maxX += deltaX;
                normalX = -stepX;
                normalY = 0;
                normalZ = 0;
            } else if (maxY <= maxZ) {
                y += stepY;
                distance = maxY;
                maxY += deltaY;
                normalX = 0;
                normalY = -stepY;
                normalZ = 0;
            } else {
                z += stepZ;
                distance = maxZ;
                maxZ += deltaZ;
                normalX = 0;
                normalY = 0;
                normalZ = -stepZ;
            }
        }
        return null;
    }

    // Пустая ячейка — можно ставить блок.
    public static boolean isEmpty(BlockAccess access, int x, int y, int z) {
        return access.blockAt(x, y, z) == BlockType.AIR;
    }
}
