package monospace.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Единая конфигурация движка.
 *
 * Источники значений по убыванию приоритета:
 * 1. системное свойство {@code -Dmonospace.<ключ>=...} (удобно для быстрых проверок);
 * 2. файл ресурсов {@code /config/engine.properties};
 * 3. значение по умолчанию из кода.
 *
 * Все значения проверяются: недопустимое заменяется значением по умолчанию,
 * а в консоль пишется предупреждение на английском.
 */
public final class EngineConfig {

    private static final String CONFIG_RESOURCE = "/config/engine.properties";
    private static final String SYSTEM_PREFIX = "monospace.";
    private static final String WARN_PREFIX = "Config: ";

    // --- Окно ---
    public final int windowWidth;
    public final int windowHeight;
    public final boolean fullscreen;
    public final boolean vsync;
    public final String title;

    // --- Камера ---
    // true — стартуем в режиме от первого лица, false — в режиме облёта.
    public final boolean cameraFirstPerson;

    // --- Рендеринг ---
    public final boolean shadows;
    public final int shadowMapSize;
    public final int maxLights;
    public final float clearR;
    public final float clearG;
    public final float clearB;

    // --- ASCII ---
    public final boolean asciiEnabled;
    public final int cellSize;
    public final int minCellSize;
    public final int maxCellSize;
    public final float glyphGain;
    public final float glyphBackground;
    public final float asciiExposure;
    // Затухание по расстоянию: ближе fadeStart — символ полной яркости,
    // дальше fadeEnd — символ полностью гаснет. intensity задаёт силу эффекта.
    public final boolean fadeEnabled;
    public final float fadeStart;
    public final float fadeEnd;
    public final float fadeIntensity;

    // --- Освещение ---
    public final float ambientR;
    public final float ambientG;
    public final float ambientB;
    public final float sunDirX;
    public final float sunDirY;
    public final float sunDirZ;
    public final float sunR;
    public final float sunG;
    public final float sunB;
    public final float sunIntensity;

    // --- Мир ---
    public final long worldSeed;
    public final float worldAmplitude;
    public final float worldFrequency;
    public final float worldSurfaceOffsetY;

    // --- Чанки ---
    // Горизонтальный размер чанка и высота вертикальной секции в блоках.
    public final int chunkSizeXZ;
    public final int chunkSectionHeight;
    // Радиус подгрузки в чанках: по горизонтали и по вертикали.
    public final int chunkLoadRadiusXZ;
    public final int chunkLoadRadiusY;
    // Проявление чанка при загрузке: длительность и начальная яркость.
    public final float chunkFadeIn;
    public final float chunkFadeFrom;

    // --- Взаимодействие с блоками ---
    // Дальность луча, задержка разрушения и длительность анимации.
    public final float interactionReach;
    public final float interactionBreakDelay;
    public final float interactionAnimationSeconds;

    // --- Отладка ---
    public final boolean smokeTest;
    public final int smokeFrames;
    public final String screenshotPath;
    public final String atlasDumpPath;
    public final String modelsDirectory;
    public final String fontPath;

    private EngineConfig(Reader reader) {
        windowWidth = reader.intValue("window.width", 1600, 320, 16384);
        windowHeight = reader.intValue("window.height", 900, 240, 16384);
        fullscreen = reader.boolValue("window.fullscreen", true);
        vsync = reader.boolValue("window.vsync", true);
        title = reader.string("window.title", "Monospace");
        cameraFirstPerson = reader.boolValue("camera.firstPerson", true);

        shadows = reader.boolValue("render.shadows", true);
        shadowMapSize = reader.intValue("render.shadowMapSize", 2048, 256, 8192);
        maxLights = reader.intValue("render.maxLights", 8, 1, 32);

        float[] clear = reader.vector("render.clearColor", new float[] {0f, 0f, 0f});
        clearR = clear[0];
        clearG = clear[1];
        clearB = clear[2];

        minCellSize = reader.intValue("ascii.minCellSize", 4, 2, 128);
        maxCellSize = reader.intValue("ascii.maxCellSize", 64, minCellSize, 128);
        cellSize = reader.intValue("ascii.cellSize", 16, minCellSize, maxCellSize);
        asciiEnabled = reader.boolValue("ascii.enabled", true);
        glyphGain = reader.floatValue("ascii.glyphGain", 1.1f, 0f, 8f);
        glyphBackground = reader.floatValue("ascii.background", 0f, 0f, 1f);
        asciiExposure = reader.floatValue("ascii.exposure", 1.0f, 0f, 8f);

        // Чанки читаются раньше затухания: от радиуса подгрузки зависит,
        // где заканчивается видимый мир и где начинать гасить символы.
        chunkSizeXZ = reader.intValue("chunk.sizeXZ", 16, 4, 64);
        chunkSectionHeight = reader.intValue("chunk.sectionHeight", 256, 16, 1024);
        chunkLoadRadiusXZ = reader.intValue("chunk.loadRadiusXZ", 1, 0, 8);
        chunkLoadRadiusY = reader.intValue("chunk.loadRadiusY", 1, 0, 4);
        chunkFadeIn = reader.floatValue("chunk.fadeIn", 0.5f, 0.0f, 5.0f);
        chunkFadeFrom = reader.floatValue("chunk.fadeFrom", 0.2f, 0.0f, 1.0f);

        // Край загруженного мира: столько блоков видно в каждую сторону.
        float worldEdge = Math.max(chunkLoadRadiusXZ, 1) * chunkSizeXZ;

        fadeEnabled = reader.boolValue("ascii.fadeEnabled", true);
        // По умолчанию гашение начинается у последней четверти видимого мира
        // и заканчивается на его краю.
        fadeStart = reader.floatValue("ascii.fadeStart", worldEdge * 0.75f, 0f, 10000f);
        float configuredEnd = reader.floatValue("ascii.fadeEnd", worldEdge, 0f, 10000f);
        if (configuredEnd <= fadeStart) {
            // Конец должен быть дальше начала, иначе деление на ноль в шейдере.
            fadeEnd = fadeStart + 0.001f;
            reader.warn("ascii.fadeEnd must be greater than ascii.fadeStart, using "
                    + fadeEnd);
        } else {
            fadeEnd = configuredEnd;
        }
        fadeIntensity = reader.floatValue("ascii.fadeIntensity", 0.85f, 0f, 1f);

        float[] ambient = reader.vector("lighting.ambient", new float[] {0.25f, 0.25f, 0.30f});
        ambientR = ambient[0];
        ambientG = ambient[1];
        ambientB = ambient[2];

        float[] direction = reader.vector("lighting.sun.direction", new float[] {-0.45f, -1f, -0.55f});
        float length = (float) Math.sqrt(direction[0] * direction[0]
                + direction[1] * direction[1] + direction[2] * direction[2]);
        if (length < 1e-5f) {
            reader.warn("lighting.sun.direction is zero, using (0,-1,0)");
            sunDirX = 0f;
            sunDirY = -1f;
            sunDirZ = 0f;
        } else {
            sunDirX = direction[0] / length;
            sunDirY = direction[1] / length;
            sunDirZ = direction[2] / length;
        }

        float[] sun = reader.vector("lighting.sun.color", new float[] {1f, 0.97f, 0.92f});
        sunR = sun[0];
        sunG = sun[1];
        sunB = sun[2];
        sunIntensity = reader.floatValue("lighting.sun.intensity", 1.1f, 0f, 100f);

        // Мир: seed определяет, каким получится рельеф.
        worldSeed = reader.longValue("world.seed", 1337L);
        worldAmplitude = reader.floatValue("world.amplitude", 4.0f, 0.0f, 64.0f);
        worldFrequency = reader.floatValue("world.frequency", 0.06f, 0.001f, 1.0f);
        worldSurfaceOffsetY = reader.floatValue("world.surfaceOffsetY", -8.0f, -128.0f, 128.0f);

        interactionReach = reader.floatValue("interaction.reach", 6.0f, 1.0f, 64.0f);
        interactionBreakDelay = reader.floatValue("interaction.breakDelay", 0.35f, 0.05f, 5.0f);
        interactionAnimationSeconds = reader.floatValue("interaction.animation", 0.15f, 0.02f, 2.0f);

        smokeTest = reader.boolValue("debug.smokeTest", false);
        smokeFrames = reader.intValue("debug.smokeFrames", 120, 1, 100000);
        screenshotPath = reader.optionalString("debug.screenshot");
        atlasDumpPath = reader.optionalString("debug.atlasDump");
        modelsDirectory = reader.string("debug.modelsDir", "models");
        fontPath = reader.optionalString("debug.font");
    }

    public static EngineConfig load() {
        return new EngineConfig(new Reader(loadProperties()));
    }

    private static Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream stream = EngineConfig.class.getResourceAsStream(CONFIG_RESOURCE)) {
            if (stream != null) {
                properties.load(new java.io.InputStreamReader(stream, StandardCharsets.UTF_8));
            } else {
                System.out.println(WARN_PREFIX + "resource " + CONFIG_RESOURCE
                        + " not found, using built-in defaults");
            }
        } catch (IOException e) {
            System.out.println(WARN_PREFIX + "failed to read " + CONFIG_RESOURCE + ": " + e.getMessage());
        }
        return properties;
    }

    /**
     * Читает значения и проверяет их. Хранит набор предупреждений, чтобы не
     * дублировать логику проверок в каждом поле.
     */
    private static final class Reader {
        private final Properties properties;

        Reader(Properties properties) {
            this.properties = properties;
        }

        void warn(String message) {
            System.out.println(WARN_PREFIX + message);
        }

        // Системное свойство важнее файла, файл важнее значения по умолчанию.
        String string(String key, String fallback) {
            String value = raw(key);
            return value == null || value.isBlank() ? fallback : value.trim();
        }

        String optionalString(String key) {
            String value = raw(key);
            return value == null || value.isBlank() ? null : value.trim();
        }

        boolean boolValue(String key, boolean fallback) {
            String value = raw(key);
            if (value == null || value.isBlank()) {
                return fallback;
            }
            String normalized = value.trim().toLowerCase();
            if (normalized.equals("true") || normalized.equals("1") || normalized.equals("yes")) {
                return true;
            }
            if (normalized.equals("false") || normalized.equals("0") || normalized.equals("no")) {
                return false;
            }
            warn(key + "=\"" + value + "\" is not a boolean, using " + fallback);
            return fallback;
        }

        int intValue(String key, int fallback, int min, int max) {
            String value = raw(key);
            if (value == null || value.isBlank()) {
                return clamp(fallback, min, max);
            }
            try {
                int parsed = Integer.parseInt(value.trim());
                if (parsed < min || parsed > max) {
                    int clamped = clamp(parsed, min, max);
                    warn(key + "=" + parsed + " is out of range [" + min + ".." + max
                            + "], using " + clamped);
                    return clamped;
                }
                return parsed;
            } catch (NumberFormatException e) {
                warn(key + "=\"" + value + "\" is not an integer, using " + fallback);
                return clamp(fallback, min, max);
            }
        }

        // Длинное целое: нужно для seed, который не помещается в int.
        long longValue(String key, long fallback) {
            String value = raw(key);
            if (value == null || value.isBlank()) {
                return fallback;
            }
            try {
                return Long.parseLong(value.trim());
            } catch (NumberFormatException e) {
                warn(key + "=\"" + value + "\" is not a long, using " + fallback);
                return fallback;
            }
        }

        float floatValue(String key, float fallback, float min, float max) {            String value = raw(key);
            if (value == null || value.isBlank()) {
                return clamp(fallback, min, max);
            }
            try {
                float parsed = Float.parseFloat(value.trim());
                if (Float.isNaN(parsed) || parsed < min || parsed > max) {
                    float clamped = clamp(parsed, min, max);
                    warn(key + "=" + parsed + " is out of range [" + min + ".." + max
                            + "], using " + clamped);
                    return clamped;
                }
                return parsed;
            } catch (NumberFormatException e) {
                warn(key + "=\"" + value + "\" is not a number, using " + fallback);
                return clamp(fallback, min, max);
            }
        }

        // Вектор из трёх чисел, записанных через запятую: "0.1,0.2,0.3".
        float[] vector(String key, float[] fallback) {
            String value = raw(key);
            if (value == null || value.isBlank()) {
                return fallback.clone();
            }
            String[] parts = value.trim().split("\\s*,\\s*");
            if (parts.length != 3) {
                warn(key + "=\"" + value + "\" must have 3 comma-separated numbers, using default");
                return fallback.clone();
            }
            try {
                return new float[] {
                        Float.parseFloat(parts[0]),
                        Float.parseFloat(parts[1]),
                        Float.parseFloat(parts[2])
                };
            } catch (NumberFormatException e) {
                warn(key + "=\"" + value + "\" contains a non-number, using default");
                return fallback.clone();
            }
        }

        // Ищет системное свойство monospace.<key>, затем ключ в файле ресурсов.
        private String raw(String key) {
            String system = System.getProperty(SYSTEM_PREFIX + key);
            if (system != null) {
                return system;
            }
            // Совместимость со старыми короткими флагами (-Dmonospace.smoke и т.п.).
            String alias = LegacyAlias.of(key);
            if (alias != null) {
                String legacy = System.getProperty(SYSTEM_PREFIX + alias);
                if (legacy != null) {
                    return legacy;
                }
            }
            return properties.getProperty(key);
        }
    }

    // Старые короткие флаги, которые использовались до появления конфига.
    private static final class LegacyAlias {
        static String of(String key) {
            return switch (key) {
                case "debug.smokeTest" -> "smoke";
                case "debug.screenshot" -> "screenshot";
                case "debug.atlasDump" -> "atlas";
                case "debug.modelsDir" -> "models";
                case "debug.font" -> "font";
                case "ascii.enabled" -> "ascii";
                case "render.shadows" -> "shadows";
                case "ascii.cellSize" -> "cell";
                default -> null;
            };
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
