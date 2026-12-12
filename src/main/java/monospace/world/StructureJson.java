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
 * Minecraft: палитра блоков + список непустых блоков в локальных координатах.
 *
 * Воздух не записывается: размер области задаёт полный объём, а отсутствующие
 * в списке позиции означают воздух. Локальные координаты отсчитываются от
 * первого угла, который выбрал игрок, а не от минимального.
 */
public final class StructureJson {

    private StructureJson() {
    }

    public static JsonObject toJson(BlockAccess access, BlockPos first, BlockPos second,
                                    String name) {
        return toJson(access, first, second, name, false, false);
    }

    /**
     * @param firstAir  первый угол не записывать, даже если в мире там блок
     * @param secondAir второй угол не записывать, даже если в мире там блок
     */
    public static JsonObject toJson(BlockAccess access, BlockPos first, BlockPos second,
                                    String name, boolean firstAir, boolean secondAir) {
        SelectionBox box = SelectionBox.of(first, second);

        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.addProperty("name", name);

        JsonArray size = new JsonArray();
        size.add(box.sizeX());
        size.add(box.sizeY());
        size.add(box.sizeZ());
        root.add("size", size);

        // Палитра строится только по непустым блокам.
        Map<String, Integer> paletteIndex = new LinkedHashMap<>();
        JsonArray blocks = new JsonArray();

        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    if ((firstAir && x == first.x() && y == first.y() && z == first.z())
                            || (secondAir && x == second.x() && y == second.y()
                            && z == second.z())) {
                        continue;
                    }
                    BlockType type = access.blockAt(x, y, z);
                    if (type == BlockType.AIR) {
                        continue;
                    }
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
