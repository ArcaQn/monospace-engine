package monospace.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import monospace.config.EngineConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * Разбор одного описания мира. Глобальные значения из EngineConfig служат
 * значениями по умолчанию, поэтому в JSON можно указывать только отличия.
 */
final class WorldConfigReader {

    private final EngineConfig defaults;

    WorldConfigReader(EngineConfig defaults) {
        this.defaults = defaults;
    }

    WorldConfig read(String id, JsonObject root) {
        String name = string(root, "name", id);
        long seed = root.has("seed") ? root.get("seed").getAsLong() : defaults.worldSeed;

        String generator = string(root, "generator", "terrain");
        JsonObject generatorParams = object(root, "generatorParams", new JsonObject());

        ChunkSettings chunk = readChunk(object(root, "chunk", null));
        SpawnSpec spawn = readSpawn(object(root, "spawn", null));
        WorldEnvironment environment = readEnvironment(object(root, "environment", null), chunk);

        List<FeatureSpec> features = new ArrayList<>();
        JsonArray featureArray = array(root, "features");
        if (featureArray != null) {
            for (JsonElement element : featureArray) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject feature = element.getAsJsonObject();
                String type = string(feature, "type", "");
                if (!type.isBlank()) {
                    features.add(new FeatureSpec(type, feature.deepCopy()));
                }
            }
        }

        List<AutoStructureSpec> structures = new ArrayList<>();
        JsonArray structureArray = array(root, "structures");
        if (structureArray != null) {
            for (JsonElement element : structureArray) {
                if (element.isJsonPrimitive()) {
                    structures.add(new AutoStructureSpec(element.getAsString(), 48, 1.0f));
                } else if (element.isJsonObject()) {
                    JsonObject structure = element.getAsJsonObject();
                    String template = string(structure, "template", "");
                    if (!template.isBlank()) {
                        int spacing = Math.max(8, integer(structure, "spacing", 48));
                        float chance = Math.max(0.0f, Math.min(1.0f,
                                number(structure, "chance", 1.0f)));
                        structures.add(new AutoStructureSpec(template, spacing, chance));
                    }
                }
            }
        }

        List<PortalSpec> portals = new ArrayList<>();
        JsonArray portalArray = array(root, "portals");
        if (portalArray != null) {
            int index = 0;
            for (JsonElement element : portalArray) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject portal = element.getAsJsonObject();
                if (portal.has("type")) {
                    System.err.println("World " + id + ": structure feature found in portals; "
                            + "move it to the features array");
                    continue;
                }
                String portalId = string(portal, "id", "portal_" + index);
                int x = integer(portal, "x", 0);
                int z = integer(portal, "z", 0);
                Integer y = portal.has("y") ? portal.get("y").getAsInt() : null;
                String targetWorld = string(portal, "targetWorld", "");
                String targetPortal = string(portal, "targetPortal", "");
                JsonObject targetSpawnObject = object(portal, "targetSpawn", null);
                SpawnSpec targetSpawn = targetSpawnObject == null
                        ? null : readSpawn(targetSpawnObject);
                float targetYaw = number(portal, "targetYaw", 0.0f);
                float targetPitch = number(portal, "targetPitch", 0.0f);
                boolean restore = portal.has("restoreLastPosition")
                        && portal.get("restoreLastPosition").getAsBoolean();
                portals.add(new PortalSpec(portalId, x, z, y,
                        targetWorld, targetPortal, targetSpawn,
                        targetYaw, targetPitch, restore));
                index++;
            }
        }

        return new WorldConfig(id, name, seed, generator, generatorParams,
                chunk, spawn, environment, features, structures, portals);
    }

    private ChunkSettings readChunk(JsonObject chunk) {
        int sizeXZ = defaults.chunkSizeXZ;
        int sizeY = defaults.chunkSectionHeight;
        int radiusXZ = defaults.chunkLoadRadiusXZ;
        int radiusY = defaults.chunkLoadRadiusY;
        float fadeIn = defaults.chunkFadeIn;
        float fadeFrom = defaults.chunkFadeFrom;

        if (chunk != null) {
            sizeXZ = integer(chunk, "sizeXZ", sizeXZ);
            sizeY = integer(chunk, "sizeY", sizeY);
            radiusXZ = integer(chunk, "radiusXZ", radiusXZ);
            radiusY = integer(chunk, "radiusY", radiusY);
            fadeIn = number(chunk, "fadeIn", fadeIn);
            fadeFrom = number(chunk, "fadeFrom", fadeFrom);
        }

        sizeXZ = Math.max(4, sizeXZ);
        sizeY = Math.max(16, sizeY);
        radiusXZ = Math.max(0, radiusXZ);
        radiusY = Math.max(0, radiusY);
        return new ChunkSettings(sizeXZ, sizeY, radiusXZ, radiusY,
                Math.max(0.0f, fadeIn), Math.max(0.0f, Math.min(1.0f, fadeFrom)));
    }

    private SpawnSpec readSpawn(JsonObject spawn) {
        if (spawn == null) {
            return new SpawnSpec(0, 0, null, 0.0f, 0.0f);
        }
        int x = integer(spawn, "x", 0);
        int z = integer(spawn, "z", 0);
        Integer y = spawn.has("y") ? spawn.get("y").getAsInt() : null;
        float yaw = number(spawn, "yaw", 0.0f);
        float pitch = number(spawn, "pitch", 0.0f);
        return new SpawnSpec(x, z, y, yaw, pitch);
    }

    private WorldEnvironment readEnvironment(JsonObject env, ChunkSettings chunk) {
        float[] sky = env != null ? floatArray(env, "skyColor", null) : null;
        if (sky == null) {
            sky = new float[]{defaults.clearR, defaults.clearG, defaults.clearB};
        }

        boolean fogEnabled = defaults.fogEnabled;
        float fogR = defaults.fogR;
        float fogG = defaults.fogG;
        float fogB = defaults.fogB;
        float fogStart = defaults.fogStart;
        float fogEnd = defaults.fogEnd;
        float fogVertical = defaults.fogVertical;
        JsonObject fog = env != null ? object(env, "fog", null) : null;
        if (fog != null) {
            if (fog.has("enabled")) {
                fogEnabled = fog.get("enabled").getAsBoolean();
            }
            float[] color = floatArray(fog, "color", null);
            if (color != null) {
                fogR = color[0];
                fogG = color[1];
                fogB = color[2];
            }
            fogStart = number(fog, "start", fogStart);
            fogEnd = number(fog, "end", fogEnd);
            fogVertical = number(fog, "vertical", fogVertical);
        }
        if (fogEnd <= fogStart) {
            fogEnd = fogStart + 0.001f;
        }

        float[] ambient = env != null ? floatArray(env, "ambient", null) : null;
        if (ambient == null) {
            ambient = new float[]{defaults.ambientR, defaults.ambientG, defaults.ambientB};
        }

        float sunDirX = defaults.sunDirX;
        float sunDirY = defaults.sunDirY;
        float sunDirZ = defaults.sunDirZ;
        float sunR = defaults.sunR;
        float sunG = defaults.sunG;
        float sunB = defaults.sunB;
        float sunIntensity = defaults.sunIntensity;
        JsonObject sun = env != null ? object(env, "sun", null) : null;
        if (sun != null) {
            float[] direction = floatArray(sun, "direction", null);
            if (direction != null) {
                sunDirX = direction[0];
                sunDirY = direction[1];
                sunDirZ = direction[2];
            }
            float[] color = floatArray(sun, "color", null);
            if (color != null) {
                sunR = color[0];
                sunG = color[1];
                sunB = color[2];
            }
            sunIntensity = number(sun, "intensity", sunIntensity);
        }
        float sunLength = (float) Math.sqrt(sunDirX * sunDirX + sunDirY * sunDirY
                + sunDirZ * sunDirZ);
        if (sunLength < 1.0e-5f) {
            sunDirX = 0.0f;
            sunDirY = -1.0f;
            sunDirZ = 0.0f;
        } else {
            sunDirX /= sunLength;
            sunDirY /= sunLength;
            sunDirZ /= sunLength;
        }

        WorldEnvironment.Fog fogValue = new WorldEnvironment.Fog(
                fogR, fogG, fogB, fogStart, fogEnd, fogVertical);
        WorldEnvironment.Lighting lighting = new WorldEnvironment.Lighting(
                ambient[0], ambient[1], ambient[2],
                sunDirX, sunDirY, sunDirZ,
                sunR, sunG, sunB, sunIntensity);
        return new WorldEnvironment(sky[0], sky[1], sky[2], fogEnabled,
                fogValue, lighting, chunk.sizeY(), chunk.radiusY());
    }

    private static JsonObject object(JsonObject parent, String name, JsonObject fallback) {
        if (parent == null || !parent.has(name) || !parent.get(name).isJsonObject()) {
            return fallback;
        }
        return parent.getAsJsonObject(name);
    }

    private static JsonArray array(JsonObject parent, String name) {
        if (parent == null || !parent.has(name) || !parent.get(name).isJsonArray()) {
            return null;
        }
        return parent.getAsJsonArray(name);
    }

    private static float[] floatArray(JsonObject parent, String name, float[] fallback) {
        if (parent == null || !parent.has(name) || !parent.get(name).isJsonArray()) {
            return fallback;
        }
        JsonArray array = parent.getAsJsonArray(name);
        if (array.size() != 3) {
            return fallback;
        }
        return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat(),
                array.get(2).getAsFloat()};
    }

    private static String string(JsonObject parent, String name, String fallback) {
        if (parent == null || !parent.has(name) || parent.get(name).isJsonNull()) {
            return fallback;
        }
        return parent.get(name).getAsString();
    }

    private static int integer(JsonObject parent, String name, int fallback) {
        if (parent == null || !parent.has(name) || parent.get(name).isJsonNull()) {
            return fallback;
        }
        return parent.get(name).getAsInt();
    }

    private static float number(JsonObject parent, String name, float fallback) {
        if (parent == null || !parent.has(name) || parent.get(name).isJsonNull()) {
            return fallback;
        }
        return parent.get(name).getAsFloat();
    }
}
