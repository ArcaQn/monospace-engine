package monospace.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import monospace.config.EngineConfig;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Каталог миров: читает worlds/index.json, а затем отдельный JSON на каждый мир.
 * Добавление мира не требует правок менеджера — достаточно нового файла
 * и записи в индексе.
 */
public final class WorldCatalog {

    private final Map<String, WorldConfig> worlds;
    private final String startWorld;

    private WorldCatalog(Map<String, WorldConfig> worlds, String startWorld) {
        this.worlds = Collections.unmodifiableMap(worlds);
        this.startWorld = startWorld;
    }

    public static WorldCatalog load(EngineConfig defaults) {
        JsonObject index = readJson(defaults.worldIndex);

        Map<String, WorldConfig> worlds = new LinkedHashMap<>();
        WorldConfigReader reader = new WorldConfigReader(defaults);
        JsonArray ids = index.has("worlds") ? index.getAsJsonArray("worlds") : new JsonArray();
        for (JsonElement element : ids) {
            String id = element.getAsString();
            JsonObject root = readJson("worlds/" + id + ".json");
            worlds.put(id, reader.read(id, root));
        }
        if (worlds.isEmpty()) {
            throw new IllegalStateException("No worlds found in " + defaults.worldIndex);
        }

        String start = defaults.worldStart;
        if (start == null || !worlds.containsKey(start)) {
            start = index.has("start") ? index.get("start").getAsString() : worlds.keySet().iterator().next();
        }
        if (!worlds.containsKey(start)) {
            start = worlds.keySet().iterator().next();
        }
        return new WorldCatalog(worlds, start);
    }

    private static JsonObject readJson(String path) {
        try (InputStream stream = WorldCatalog.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("World config not found: " + path);
            }
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + path + ": " + e.getMessage(), e);
        }
    }

    public Map<String, WorldConfig> worlds() {
        return worlds;
    }

    public WorldConfig config(String id) {
        return worlds.get(id);
    }

    public String startWorld() {
        return startWorld;
    }
}
