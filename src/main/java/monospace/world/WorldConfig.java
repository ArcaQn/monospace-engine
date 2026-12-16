package monospace.world;

import com.google.gson.JsonObject;

import java.util.List;

/**
 * Неизменяемая конфигурация мира, прочитанная из worlds/<id>.json.
 * Здесь только данные; генератор и сцена создаются отдельно.
 */
public record WorldConfig(String id, String name, long seed,
                          String generatorType, JsonObject generatorParams,
                          ChunkSettings chunk, SpawnSpec spawn,
                          WorldEnvironment environment,
                          List<FeatureSpec> features,
                          List<AutoStructureSpec> structures,
                          List<PortalSpec> portals) {
}
