package monospace.world.generation.feature;

import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkPos;
import monospace.world.structure.StructureTemplate;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StructureFeatureTest {

    @Test
    void placesTemplateBlocksRelativeToOrigin() {
        StructureTemplate template = new StructureTemplate("gate", "Gate", 2, 1, 1,
                Map.of(new BlockPos(0, 0, 0), BlockType.STONE,
                        new BlockPos(1, 0, 0), BlockType.DIRT));
        Chunk chunk = new Chunk(new ChunkPos(0, 0, 0), 16, 128);

        new StructureFeature(template, new BlockPos(2, 3, 4)).generate(chunk, null);

        assertEquals(BlockType.STONE, chunk.get(2, 3, 4));
        assertEquals(BlockType.DIRT, chunk.get(3, 3, 4));
    }
}
