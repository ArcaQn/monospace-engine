package monospace.world.generation;

import com.google.gson.JsonObject;
import monospace.world.WorldConfig;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Реестр генераторов. WorldManager не знает конкретные классы: он просит
 * создать генератор по строке из JSON.
 */
public final class WorldGenerators {

    private static final Map<String, WorldGeneratorFactory> FACTORIES = new LinkedHashMap<>();

    static {
        register(new TerrainGeneratorFactory());
        register(new LiminalGeneratorFactory());
        register(new HallsGeneratorFactory());
        register(new VoidGeneratorFactory());
    }

    private WorldGenerators() {
    }

    public static void register(WorldGeneratorFactory factory) {
        FACTORIES.put(factory.type(), factory);
    }

    public static WorldGenerator create(WorldConfig config) {
        WorldGeneratorFactory factory = FACTORIES.get(config.generatorType());
        if (factory == null) {
            throw new IllegalArgumentException(
                    "Unknown world generator: " + config.generatorType()
                            + " (world " + config.id() + ")");
        }
        return factory.create(config);
    }

    // Небольшие помощники для фабрик: значения из generatorParams с запасными числами.
    static float floatParam(JsonObject params, String name, float fallback) {
        if (params == null || !params.has(name)) {
            return fallback;
        }
        return params.get(name).getAsFloat();
    }

    static int intParam(JsonObject params, String name, int fallback) {
        if (params == null || !params.has(name)) {
            return fallback;
        }
        return params.get(name).getAsInt();
    }

    private static final class TerrainGeneratorFactory implements WorldGeneratorFactory {
        @Override
        public String type() {
            return "terrain";
        }

        @Override
        public WorldGenerator create(WorldConfig config) {
            JsonObject params = config.generatorParams();
            return new TerrainGenerator(
                    config.seed(),
                    floatParam(params, "amplitude", 4.0f),
                    floatParam(params, "frequency", 0.06f),
                    floatParam(params, "surfaceOffsetY", -8.0f),
                    floatParam(params, "mountainAmplitude", 18.0f),
                    floatParam(params, "mountainThreshold", 0.25f));
        }
    }


    private static final class HallsGeneratorFactory implements WorldGeneratorFactory {
        @Override
        public String type() {
            return "halls";
        }

        @Override
        public WorldGenerator create(WorldConfig config) {
            JsonObject params = config.generatorParams();
            return new HallsGenerator(
                    intParam(params, "floorY", 40),
                    intParam(params, "roomSize", 24),
                    intParam(params, "ceilingHeight", 7));
        }
    }

    private static final class VoidGeneratorFactory implements WorldGeneratorFactory {
        @Override
        public String type() {
            return "void";
        }

        @Override
        public WorldGenerator create(WorldConfig config) {
            JsonObject params = config.generatorParams();
            return new VoidGenerator(
                    intParam(params, "platformY", 40),
                    intParam(params, "spacing", 32),
                    intParam(params, "radius", 4));
        }
    }
    private static final class LiminalGeneratorFactory implements WorldGeneratorFactory {
        @Override
        public String type() {
            return "liminal";
        }

        @Override
        public WorldGenerator create(WorldConfig config) {
            JsonObject params = config.generatorParams();
            return new LiminalGenerator(
                    intParam(params, "floorY", 40),
                    intParam(params, "floorThickness", 3),
                    intParam(params, "pillarSpacing", 24),
                    intParam(params, "pillarHeight", 8),
                    intParam(params, "slabSpacing", 32));
        }
    }
}
