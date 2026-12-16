package monospace.config;

import java.util.Properties;

/**
 * Чтение значений конфигурации с проверкой диапазонов и предупреждениями.
 *
 * Порядок приоритетов: системное свойство {@code monospace.<key>} важнее файла
 * {@code engine.properties}, файл важнее значения по умолчанию. Предупреждения
 * печатаются один раз на параметр, а не разбрасываются по всем полям конфига.
 */
final class ConfigReader {

    static final String SYSTEM_PREFIX = "monospace.";
    static final String WARN_PREFIX = "Config: ";

    private final Properties properties;

    ConfigReader(Properties properties) {
        this.properties = properties;
    }

    void warn(String message) {
        System.out.println(WARN_PREFIX + message);
    }

    String string(String key, String fallback) {
        String value = raw(key);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    // Необязательная строка: пустое значение и отсутствие ключа означают null.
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

    float floatValue(String key, float fallback, float min, float max) {
        String value = raw(key);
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

    // Вектор из трёх чисел через запятую: "0.1,0.2,0.3".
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

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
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
}
