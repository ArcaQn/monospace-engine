package monospace.world.generation.feature;

import monospace.world.FeatureSpec;
import monospace.world.WorldConfig;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;
import monospace.world.structure.StructureCatalog;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Создаёт список структур мира по конфигурации. Порядок из JSON сохраняется:
 * например, деревья появляются раньше порталов, и портал может расчистить
 * площадку вокруг себя.
 */
public final class WorldFeatures {

    private static final Map<String, WorldFeatureFactory> FACTORIES = new LinkedHashMap<>();

    static {
        register(new TreeFeatureFactory());
        register(new ShrubFeatureFactory());
        register(new StructureFeatureFactory());
    }

    private WorldFeatures() {
    }

    public static void register(WorldFeatureFactory factory) {
        FACTORIES.put(factory.type(), factory);
    }

    public static List<WorldStructure> create(WorldConfig config, WorldGenerator generator,
                                               StructureCatalog structures) {
        List<WorldStructure> features = new ArrayList<>();
        for (FeatureSpec spec : config.features()) {
            WorldFeatureFactory factory = FACTORIES.get(spec.type());
            if (factory == null) {
                System.err.println("Unknown world feature: " + spec.type()
                        + " (world " + config.id() + ")");
                continue;
            }
            WorldStructure feature = factory.create(spec, generator, structures);
            if (feature != null) {
                features.add(feature);
            }
        }
        return features;
    }
}
