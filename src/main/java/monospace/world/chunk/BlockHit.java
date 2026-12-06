package monospace.world.chunk;

/**
 * Результат трассировки луча по блокам: координаты блока и нормаль грани,
 * в которую попал луч.
 *
 * Нормаль нужна, чтобы поставить новый блок рядом с тем, в который смотрит
 * игрок: новый блок встаёт в соседнюю ячейку со стороны нормали.
 */
public record BlockHit(int x, int y, int z, int normalX, int normalY, int normalZ) {

    // Координаты соседней ячейки со стороны нормали — место для нового блока.
    public int neighbourX() {
        return x + normalX;
    }

    public int neighbourY() {
        return y + normalY;
    }

    public int neighbourZ() {
        return z + normalZ;
    }
}
