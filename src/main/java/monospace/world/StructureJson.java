package monospace.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import monospace.world.block.BlockAccess;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Сериализует выделенную область в структуру, близкую по идее к структуре
 * Minecraft: палитра блоков + список блоков в локальных координатах.
 *
 * Локальные координаты отсчитываются от первого угла, который выбрал игрок,
 * а не от минимального: так сохраняется точка привязки структуры.
 */
public final class StructureJson {

    private StructureJson() {
    }

    public static JsonObject toJson(BlockAccess access, BlockPos first, BlockPos second,
                                    String name) {
        SelectionBox box = SelectionBox.of(first, second);

        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.addProperty("name", name);

        JsonArray size = new JsonArray();
        size.add(box.sizeX());
        size.add(box.sizeY());
        size.add(box.sizeZ());
        root.add("size", size);

        // Палитра строится по мере обхода; воздух всегда индекс 0.
        Map<String, Integer> paletteIndex = new LinkedHashMap<>();
        paletteIndex.put(BlockType.AIR.name(), 0);
        JsonArray blocks = new JsonArray();

        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    BlockType type = access.blockAt(x, y, z);
                    String blockName = type.name();
                    Integer index = paletteIndex.get(blockName);
                    if (index == null) {
                        index = paletteIndex.size();
                        paletteIndex.put(blockName, index);
                    }

                    JsonObject block = new JsonObject();
                    block.addProperty("x", x - first.x());
                    block.addProperty("y", y - first.y());
                    block.addProperty("z", z - first.z());
                    block.addProperty("p", index);
                    blocks.add(block);
                }
            }
        }

        JsonArray palette = new JsonArray();
        for (String blockName : paletteIndex.keySet()) {
            palette.add(blockName);
        }
        root.add("palette", palette);
        root.add("blocks", blocks);
        return root;
    }
}
