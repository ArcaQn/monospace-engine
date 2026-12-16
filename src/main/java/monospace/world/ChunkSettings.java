package monospace.world;

/**
 * Размеры и радиусы чанков конкретного мира. Глобальные значения из
 * engine.properties используются как значения по умолчанию.
 */
public record ChunkSettings(int sizeXZ, int sizeY, int radiusXZ, int radiusY,
                            float fadeIn, float fadeFrom) {
}
