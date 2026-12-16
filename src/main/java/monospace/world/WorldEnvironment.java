package monospace.world;

/**
 * Визуальное окружение мира: небо, туман, солнечный свет и границы
 * вертикальной секции. Рендерер берёт эти значения у активного мира,
 * поэтому Classic и Dream выглядят по-разному.
 */
public record WorldEnvironment(float clearR, float clearG, float clearB,
                               boolean fogEnabled, Fog fog, Lighting lighting,
                               int sectionHeight, int loadRadiusY) {

    public record Fog(float r, float g, float b, float start, float end, float vertical) {
    }

    public record Lighting(float ambientR, float ambientG, float ambientB,
                           float sunDirX, float sunDirY, float sunDirZ,
                           float sunR, float sunG, float sunB,
                           float sunIntensity) {
    }
}
