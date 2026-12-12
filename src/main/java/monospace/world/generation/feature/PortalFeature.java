package monospace.world.generation.feature;

import monospace.world.WorldPortal;
import monospace.world.block.BlockAccess;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.generation.WorldStructure;

import java.util.List;

/**
 * Ставит блоки порталов и расчищает вокруг них место. Фича добавляется
 * последней, чтобы деревья и другие структуры не перекрывали проход.
 */
public final class PortalFeature implements WorldStructure {

    private final List<WorldPortal> portals;

    public PortalFeature(List<WorldPortal> portals) {
        this.portals = portals;
    }

    @Override
    public void generate(Chunk chunk, BlockAccess access) {
        int size = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = minY + chunk.sizeY() - 1;

        for (WorldPortal portal : portals) {
            BlockPos block = portal.block();
            if (block.y() < minY || block.y() > maxY) {
                continue;
            }
            int localX = block.x() - chunk.worldMinX();
            int localZ = block.z() - chunk.worldMinZ();
            if (localX < 0 || localX >= size || localZ < 0 || localZ >= size) {
                continue;
            }

            // Проход перед порталом: три блока вверх и площадка 3x3.
            for (int dy = 1; dy <= 3; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int lx = localX + dx;
                        int lz = localZ + dz;
                        int ly = block.y() - minY + dy;
                        if (lx >= 0 && lx < size && lz >= 0 && lz < size
                                && ly >= 0 && ly < chunk.sizeY()) {
                            chunk.set(lx, ly, lz, BlockType.AIR);
                        }
                    }
                }
            }

            chunk.set(localX, block.y() - minY, localZ, BlockType.PORTAL);
        }
    }
}
