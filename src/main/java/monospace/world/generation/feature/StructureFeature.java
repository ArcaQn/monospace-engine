package monospace.world.generation.feature;

import monospace.world.block.BlockAccess;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.generation.WorldStructure;
import monospace.world.structure.StructureTemplate;

import java.util.Map;

/**
 * Размещает пользовательскую структуру из structures/*.json.
 *
 * origin — мировая координата первого угла, относительно которого в шаблоне
 * записаны локальные координаты блоков.
 */
public final class StructureFeature implements WorldStructure {

    private final StructureTemplate template;
    private final BlockPos origin;

    public StructureFeature(StructureTemplate template, BlockPos origin) {
        this.template = template;
        this.origin = origin;
    }

    @Override
    public void generate(Chunk chunk, BlockAccess access) {
        for (Map.Entry<BlockPos, BlockType> entry : template.blocks().entrySet()) {
            BlockPos local = entry.getKey();
            int worldX = origin.x() + local.x();
            int worldY = origin.y() + local.y();
            int worldZ = origin.z() + local.z();

            if (worldX < chunk.worldMinX() || worldX >= chunk.worldMinX() + chunk.sizeXZ()
                    || worldZ < chunk.worldMinZ() || worldZ >= chunk.worldMinZ() + chunk.sizeXZ()
                    || worldY < chunk.worldMinY() || worldY >= chunk.worldMinY() + chunk.sizeY()) {
                continue;
            }

            chunk.set(worldX - chunk.worldMinX(),
                    worldY - chunk.worldMinY(),
                    worldZ - chunk.worldMinZ(),
                    entry.getValue());
        }
    }
}
