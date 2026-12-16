package monospace.world.structure;

import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureCatalogTest {

    @Test
    void loadsSavedStructureAndSkipsAir(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("gate.json"), """
                {
                  "version": 1,
                  "name": "Gate",
                  "size": [2, 1, 1],
                  "palette": ["air", "stone", "dirt"],
                  "blocks": [
                    { "x": 0, "y": 0, "z": 0, "p": 1 },
                    { "x": 1, "y": 0, "z": 0, "p": 2 },
                    { "x": 1, "y": 1, "z": 0, "p": 0 }
                  ]
                }
                """);

        StructureCatalog catalog = StructureCatalog.load(tempDir);
        StructureTemplate gate = catalog.find("gate");

        assertNotNull(gate);
        assertEquals("Gate", gate.name());
        assertEquals(2, gate.sizeX());
        assertEquals(1, gate.sizeY());
        assertEquals(1, gate.sizeZ());
        assertEquals(2, gate.blocks().size());
        assertEquals(BlockType.STONE, gate.blocks().get(new BlockPos(0, 0, 0)));
        assertEquals(BlockType.DIRT, gate.blocks().get(new BlockPos(1, 0, 0)));
        assertTrue(gate.blocks().values().stream().noneMatch(type -> type == BlockType.AIR));
    }

    @Test
    void missingDirectoryIsAnEmptyCatalog(@TempDir Path tempDir) {
        assertTrue(StructureCatalog.load(tempDir.resolve("missing")).templates().isEmpty());
    }
}
