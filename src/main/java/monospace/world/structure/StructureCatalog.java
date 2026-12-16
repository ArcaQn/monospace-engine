package monospace.world.structure;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Каталог пользовательских структур из structures/*.json.
 * Файлы создаются инструментом выделения (F7), а здесь только читаются.
 *
 * Отсутствие каталога — нормальная ситуация: в мире просто нет пользовательских
 * структур, пока игрок ничего не сохранил.
 */
public final class StructureCatalog {

    private final Map<String, StructureTemplate> templates;

    private StructureCatalog(Map<String, StructureTemplate> templates) {
        this.templates = Collections.unmodifiableMap(templates);
    }

    public static StructureCatalog empty() {
        return new StructureCatalog(Map.of());
    }

    public static StructureCatalog load(Path directory) {
        if (!Files.isDirectory(directory)) {
            return empty();
        }
        Map<String, StructureTemplate> templates = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> {
                        try {
                            StructureTemplate template = read(path);
                            templates.put(template.id(), template);
                        } catch (Exception e) {
                            System.err.println("Skipping structure " + path.getFileName()
                                    + ": " + e.getMessage());
                        }
                    });
        } catch (IOException e) {
            System.err.println("Failed to scan structures directory: " + e.getMessage());
        }
        return new StructureCatalog(templates);
    }

    public StructureTemplate find(String id) {
        return templates.get(id);
    }

    public Map<String, StructureTemplate> templates() {
        return templates;
    }

    private static StructureTemplate read(Path path) throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
                .getAsJsonObject();

        String id = removeExtension(path.getFileName().toString());
        String name = root.has("name") ? root.get("name").getAsString() : id;

        JsonArray size = root.getAsJsonArray("size");
        int sizeX = size.get(0).getAsInt();
        int sizeY = size.get(1).getAsInt();
        int sizeZ = size.get(2).getAsInt();

        JsonArray palette = root.getAsJsonArray("palette");
        BlockType[] types = new BlockType[palette.size()];
        for (int i = 0; i < palette.size(); i++) {
            types[i] = BlockType.byName(palette.get(i).getAsString());
        }

        Map<BlockPos, BlockType> blocks = new LinkedHashMap<>();
        JsonArray blockArray = root.getAsJsonArray("blocks");
        for (JsonElement element : blockArray) {
            JsonObject block = element.getAsJsonObject();
            int paletteIndex = block.get("p").getAsInt();
            if (paletteIndex < 0 || paletteIndex >= types.length) {
                continue;
            }
            BlockType type = types[paletteIndex];
            if (type == null || type == BlockType.AIR) {
                continue;
            }
            BlockPos pos = new BlockPos(block.get("x").getAsInt(),
                    block.get("y").getAsInt(), block.get("z").getAsInt());
            blocks.put(pos, type);
        }

        return new StructureTemplate(id, name, sizeX, sizeY, sizeZ, blocks);
    }

    private static String removeExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }
}
