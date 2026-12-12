package monospace.world.structure;

import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;

import java.util.Map;

/**
 * Готовый шаблон структуры, прочитанный из structures/*.json.
 *
 * Блоки заданы в локальных координатах относительно первого угла,
 * который был выбран при сохранении. Воздух в шаблон не входит.
 */
public record StructureTemplate(String id, String name,
                                int sizeX, int sizeY, int sizeZ,
                                Map<BlockPos, BlockType> blocks) {

    public StructureTemplate {
        blocks = Map.copyOf(blocks);
    }

    public int minX() {
        return blocks.keySet().stream().mapToInt(BlockPos::x).min().orElse(0);
    }

    public int maxX() {
        return blocks.keySet().stream().mapToInt(BlockPos::x).max().orElse(0);
    }

    public int minY() {
        return blocks.keySet().stream().mapToInt(BlockPos::y).min().orElse(0);
    }

    public int minZ() {
        return blocks.keySet().stream().mapToInt(BlockPos::z).min().orElse(0);
    }

    public int maxZ() {
        return blocks.keySet().stream().mapToInt(BlockPos::z).max().orElse(0);
    }
}
