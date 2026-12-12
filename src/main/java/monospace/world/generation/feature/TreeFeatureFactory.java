package monospace.world.generation.feature;

import com.google.gson.JsonObject;
import monospace.world.FeatureSpec;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;
import monospace.world.structure.StructureCatalog;

final class TreeFeatureFactory implements WorldFeatureFactory {

    @Override
    public String type() {
        return "trees";
    }

    @Override
    public WorldStructure create(FeatureSpec spec, WorldGenerator generator,
                                 StructureCatalog structures) {
        JsonObject params = spec.params();
        float density = params.has("density") ? params.get("density").getAsFloat() : 0.02f;
        long seed = params.has("seed") ? params.get("seed").getAsLong() : 0L;
        return new TreeFeature(seed, density, generator);
    }
}
