package monospace.world.chunk;

/**
 * Координаты чанка в трёхмерной сетке.
 *
 * Чанк — это вертикальная колонна блоков (sizeXZ × sizeY × sizeXZ), поэтому
 * индекс по Y тоже есть: мир не ограничен по высоте, и чанки бывают
 * с отрицательными координатами по всем трём осям.
 */
public record ChunkPos(int x, int y, int z) {

    // Чанк, в который попадает блок с мировыми координатами.
    // floorDiv нужен, чтобы отрицательные координаты относились к соседнему
    // чанку, а не к нулевому: -1 / 16 в Java даёт 0, а floorDiv(-1, 16) даёт -1.
    public static ChunkPos ofBlock(int blockX, int blockY, int blockZ, int sizeXZ, int sizeY) {
        return new ChunkPos(
                Math.floorDiv(blockX, sizeXZ),
                Math.floorDiv(blockY, sizeY),
                Math.floorDiv(blockZ, sizeXZ));
    }
}
