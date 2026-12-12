package monospace.world.structure;

import monospace.world.block.BlockAccess;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkPos;
import monospace.world.generation.WorldGenerator;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScatteredStructureFeatureTest {

    private static final WorldGenerator FLAT = new WorldGenerator() {
        @Override
        public void generate(Chunk chunk) {
        }

        @Override
        public BlockType blockAt(int x, int y, int z) {
            return BlockType.AIR;
        }

        @Override
        public int surfaceHeight(int x, int z) {
            return 10;
        }
    };

    @Test
    void placesStructureOnSurfaceInEachGridCell() {
        StructureTemplate template = new StructureTemplate("arch", "Arch", 1, 1, 1,
                Map.of(new BlockPos(0, 0, 0), BlockType.STONE));
        ScatteredStructureFeature feature = new ScatteredStructureFeature(
                template, "arch", FLAT, 1L, 16, 1.0f);

        Chunk chunk = new Chunk(new ChunkPos(0, 0, 0), 16, 128);
        feature.generate(chunk, (BlockAccess) FLAT);

        // Ячейка 0 с шагом 16, центр (8,8), поверхность 10, блок на 11.
        assertEquals(BlockType.STONE, chunk.get(8, 11, 8));
    }
}
