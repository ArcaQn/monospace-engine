package monospace.world.structure;

import monospace.world.block.BlockAccess;
import monospace.world.block.BlockType;
import monospace.world.block.BlockPos;
import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkPos;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AutoStructurePlacerTest {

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
    void placesFirstStructureInFrontOfSpawnOnSurface() {
        StructureTemplate template = new StructureTemplate("arch", "Arch", 1, 1, 1,
                Map.of(new BlockPos(0, 0, 0), BlockType.STONE));

        List<WorldStructure> structures = AutoStructurePlacer.place(
                template, "arch", 0, 0, null, 1, 32, FLAT);
        assertEquals(1, structures.size());

        Chunk chunk = new Chunk(new ChunkPos(0, 0, -1), 16, 128);
        structures.get(0).generate(chunk, (BlockAccess) FLAT);

        // Поверхность 10, нижний блок шаблона на +1, z = spawn.z - 16.
        assertEquals(BlockType.STONE, chunk.get(0, 11, 0));
    }
}
