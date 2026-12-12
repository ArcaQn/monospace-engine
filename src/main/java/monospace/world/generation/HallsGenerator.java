package monospace.world.generation;

import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;

/**
 * Мир бесконечных залов: повторяющиеся комнаты с полом, потолком и стенами,
 * в которых оставлены проёмы. Похоже на лиминальное пространство, но при этом
 * по нему можно ходить и найти портал.
 */
public final class HallsGenerator implements WorldGenerator {

    private final int floorY;
    private final int roomSize;
    private final int ceilingHeight;

    public HallsGenerator(int floorY, int roomSize, int ceilingHeight) {
        this.floorY = floorY;
        this.roomSize = Math.max(12, roomSize);
        this.ceilingHeight = Math.max(5, ceilingHeight);
    }

    @Override
    public int surfaceHeight(int x, int z) {
        return floorY;
    }

    @Override
    public void generate(Chunk chunk) {
        int sizeXZ = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = chunk.worldMinY() + chunk.sizeY() - 1;
        int ceilingY = floorY + ceilingHeight;

        for (int localX = 0; localX < sizeXZ; localX++) {
            for (int localZ = 0; localZ < sizeXZ; localZ++) {
                int x = chunk.worldMinX() + localX;
                int z = chunk.worldMinZ() + localZ;

                if (floorY >= minY && floorY <= maxY) {
                    chunk.set(localX, floorY - minY, localZ, floorBlock(x, z));
                }

                if (ceilingY >= minY && ceilingY <= maxY) {
                    chunk.set(localX, ceilingY - minY, localZ, ceilingBlock(x, z));
                }

                int from = Math.max(minY, floorY + 1);
                int to = Math.min(maxY, ceilingY - 1);
                for (int y = from; y <= to; y++) {
                    if (isWall(x, z)) {
                        chunk.set(localX, y - minY, localZ, BlockType.DREAM_STONE);
                    }
                }
            }
        }
    }

    @Override
    public BlockType blockAt(int x, int y, int z) {
        if (y == floorY) {
            return floorBlock(x, z);
        }
        if (y == floorY + ceilingHeight) {
            return ceilingBlock(x, z);
        }
        if (y > floorY && y < floorY + ceilingHeight && isWall(x, z)) {
            return BlockType.DREAM_STONE;
        }
        return BlockType.AIR;
    }

    private BlockType floorBlock(int x, int z) {
        return (Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0)
                ? BlockType.DREAM_CRYSTAL : BlockType.DREAM_STONE;
    }

    private BlockType ceilingBlock(int x, int z) {
        return (Math.floorMod(x, 16) == 0 && Math.floorMod(z, 16) == 0)
                ? BlockType.DREAM_CRYSTAL : BlockType.DREAM_STONE;
    }

    // Стены стоят на границах комнат, но в середине каждой стены оставлен проём.
    private boolean isWall(int x, int z) {
        int localX = Math.floorMod(x, roomSize);
        int localZ = Math.floorMod(z, roomSize);
        int middle = roomSize / 2;
        boolean openingX = Math.abs(localZ - middle) <= 1;
        boolean openingZ = Math.abs(localX - middle) <= 1;

        if (localX == 0) {
            return !openingX;
        }
        if (localZ == 0) {
            return !openingZ;
        }
        return false;
    }
}
