package monospace.world;

import com.google.gson.JsonObject;

/**
 * Описание структуры/объекта в конфигурации мира. type выбирает фабрику,
 * params передаются ей без изменений.
 */
public record FeatureSpec(String type, JsonObject params) {
}
