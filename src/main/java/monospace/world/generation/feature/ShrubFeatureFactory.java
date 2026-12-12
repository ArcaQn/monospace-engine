package monospace.world.generation.feature;

import com.google.gson.JsonObject;
import monospace.world.FeatureSpec;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;

final class ShrubFeatureFactory implements WorldFeatureFactory {

    @Override
    public String type() {
        return "shrubs";
    }

    @Override
    public WorldStructure create(FeatureSpec spec, WorldGenerator generator) {
        JsonObject params = spec.params();
        float density = params.has("density") ? params.get("density").getAsFloat() : 0.05f;
        long seed = params.has("seed") ? params.get("seed").getAsLong() : 0L;
        return new ShrubFeature(seed, density, generator);
    }
}
