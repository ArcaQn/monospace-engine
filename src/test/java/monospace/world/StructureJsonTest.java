package monospace.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import monospace.world.block.BlockAccess;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки экспорта выделенной области: размеры по трём осям,
 * локальные координаты от первого угла и палитра BlockType.
 */
class StructureJsonTest {

    private static final BlockAccess WORLD = (x, y, z) -> {
        if (x == 10 && y == 5 && z == 10) return BlockType.STONE;
        if (x == 11 && y == 5 && z == 10) return BlockType.DIRT;
        if (x == 11 && y == 6 && z == 10) return BlockType.GRASS;
        return BlockType.AIR;
    };

    @Test
    void exportsSizeAndLocalCoordinatesRelativeToFirstCorner() {
        BlockPos first = new BlockPos(10, 5, 10);
        BlockPos second = new BlockPos(11, 6, 11);

        JsonObject json = StructureJson.toJson(WORLD, first, second, "test");

        JsonArray size = json.getAsJsonArray("size");
        assertEquals(2, size.get(0).getAsInt());
        assertEquals(2, size.get(1).getAsInt());
        assertEquals(2, size.get(2).getAsInt());

        JsonArray palette = json.getAsJsonArray("palette");
        assertTrue(contains(palette, "stone"));
        assertTrue(contains(palette, "dirt"));
        assertTrue(contains(palette, "grass"));

        JsonArray blocks = json.getAsJsonArray("blocks");
        assertEquals(3, blocks.size());

        JsonObject grass = findBlock(blocks, 1, 1, 0);
        assertNotNull(grass);
        assertEquals("grass", palette.get(grass.get("p").getAsInt()).getAsString());

        // Воздух не должен попадать ни в палитру, ни в список блоков.
        assertNull(findBlock(blocks, 0, 1, 0));
        assertFalse(contains(palette, "air"));
    }

    @Test
    void localCoordinatesUseFirstCornerEvenWhenItIsTheMaxCorner() {
        BlockPos first = new BlockPos(11, 6, 10);
        BlockPos second = new BlockPos(10, 5, 10);

        JsonObject json = StructureJson.toJson(WORLD, first, second, "test");
        JsonArray blocks = json.getAsJsonArray("blocks");

        // (10,5,10) относительно первого угла (11,6,10) — это (-1,-1,0).
        JsonObject stone = findBlock(blocks, -1, -1, 0);
        assertNotNull(stone);
        JsonArray palette = json.getAsJsonArray("palette");
        assertEquals("stone", palette.get(stone.get("p").getAsInt()).getAsString());

        SelectionBox box = SelectionBox.of(first, second);
        assertEquals(2, box.sizeX());
        assertEquals(2, box.sizeY());
        assertEquals(1, box.sizeZ());
        assertEquals(4, box.blockCount());
    }

    private static boolean contains(JsonArray array, String value) {
        for (JsonElement element : array) {
            if (element.getAsString().equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static JsonObject findBlock(JsonArray blocks, int x, int y, int z) {
        for (JsonElement element : blocks) {
            JsonObject block = element.getAsJsonObject();
            if (block.get("x").getAsInt() == x
                    && block.get("y").getAsInt() == y
                    && block.get("z").getAsInt() == z) {
                return block;
            }
        }
        return null;
    }
}
