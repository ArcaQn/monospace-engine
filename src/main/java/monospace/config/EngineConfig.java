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
        
    // --- Окно ---
    public final int windowWidth;
    public final int windowHeight;
    public final boolean fullscreen;
    public final boolean vsync;
    public final String title;
    // Имя или индекс монитора для полноэкранного режима; null — монитор по умолчанию.
    public final String windowMonitor;

    // --- Камера ---
    // true — стартуем в режиме от первого лица, false — в режиме облёта.
    public final boolean cameraFirstPerson;
    // Вертикальный угол обзора в градусах.
    public final float cameraFov;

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
    // Подложка под символами: затемнённый цвет объектов, чтобы символы читались.
    // Небо — это render.clearColor, отдельного цвета у ASCII-режима нет.
    public final boolean asciiBackground;
    public final float backgroundDarkness;
    public final float asciiExposure;
    // Затухание по расстоянию: ближе fadeStart — символ полной яркости,
    // дальше fadeEnd — символ полностью гаснет. intensity задаёт силу эффекта.
    public final boolean fadeEnabled;
    public final float fadeStart;
    public final float fadeEnd;
    public final float fadeIntensity;

    // --- Туман ---
    // Белая дымка: в неё уходят далёкие объекты и границы вертикальной секции.
    public final boolean fogEnabled;
    public final float fogR;
    public final float fogG;
    public final float fogB;
    public final float fogStart;
    public final float fogEnd;
    public final float fogVertical;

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
    // Стартовый мир и каталог описаний миров.
    public final String worldStart;
    public final String worldIndex;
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

    // --- Структуры ---
    // Инструмент выделения структуры по F7 доступен только при true.
    public final boolean structureSelectionEnabled;

    // --- Отладка ---
    public final boolean smokeTest;
    public final int smokeFrames;
    // Отладочный переход через портал по id: нужен для проверки миров без мыши.
    public final String autoPortal;
    public final int autoPortalFrame;
    public final String screenshotPath;
    public final String atlasDumpPath;
    // Показывать отладочную панель сразу при запуске (иначе — по F5).
    public final boolean debugOverlay;
    public final String modelsDirectory;
    public final String fontPath;

    private EngineConfig(ConfigReader reader) {
        windowWidth = reader.intValue("window.width", 1600, 320, 16384);
        windowHeight = reader.intValue("window.height", 900, 240, 16384);
        fullscreen = reader.boolValue("window.fullscreen", true);
        vsync = reader.boolValue("window.vsync", true);
        title = reader.string("window.title", "Monospace");
        windowMonitor = reader.optionalString("window.monitor");
        cameraFirstPerson = reader.boolValue("camera.firstPerson", true);
        cameraFov = reader.floatValue("camera.fov", 60.0f, 20.0f, 120.0f);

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
        asciiBackground = reader.boolValue("ascii.background", true);
        // Насколько подложка темнее цвета объекта: 0 — чёрная, 1 — как сам объект.
        backgroundDarkness = reader.floatValue("ascii.backgroundDarkness", 0.3f, 0f, 1f);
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
        // По умолчанию гашение начинается с трети видимого мира и плавно
        // доходит до его края: так горизонт не обрывается резкой полосой.
        fadeStart = reader.floatValue("ascii.fadeStart", worldEdge * 0.35f, 0f, 10000f);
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

        fogEnabled = reader.boolValue("fog.enabled", true);
        float[] fog = reader.vector("fog.color", new float[] {1f, 1f, 1f});
        fogR = fog[0];
        fogG = fog[1];
        fogB = fog[2];
        fogStart = reader.floatValue("fog.start", worldEdge * 0.55f, 0f, 10000f);
        float configuredFogEnd = reader.floatValue("fog.end", worldEdge, 0f, 10000f);
        fogEnd = configuredFogEnd > fogStart ? configuredFogEnd : fogStart + 0.001f;
        // Ширина вертикальной зоны тумана у верхней и нижней границы секции.
        fogVertical = reader.floatValue("fog.vertical", 12.0f, 1.0f, 128.0f);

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
        worldStart = reader.optionalString("world.start");
        worldIndex = reader.string("world.index", "worlds/index.json");
        worldSeed = reader.longValue("world.seed", 1337L);
        worldAmplitude = reader.floatValue("world.amplitude", 4.0f, 0.0f, 64.0f);
        worldFrequency = reader.floatValue("world.frequency", 0.06f, 0.001f, 1.0f);
        worldSurfaceOffsetY = reader.floatValue("world.surfaceOffsetY", -8.0f, -128.0f, 128.0f);

        interactionReach = reader.floatValue("interaction.reach", 6.0f, 1.0f, 64.0f);
        interactionBreakDelay = reader.floatValue("interaction.breakDelay", 0.35f, 0.05f, 5.0f);
        interactionAnimationSeconds = reader.floatValue("interaction.animation", 0.15f, 0.02f, 2.0f);

        structureSelectionEnabled = reader.boolValue("structure.selectionEnabled", false);
        smokeTest = reader.boolValue("debug.smokeTest", false);
        smokeFrames = reader.intValue("debug.smokeFrames", 120, 1, 100000);
        autoPortal = reader.optionalString("debug.autoPortal");
        autoPortalFrame = reader.intValue("debug.autoPortalFrame", 2, 1, 100000);
        screenshotPath = reader.optionalString("debug.screenshot");
        atlasDumpPath = reader.optionalString("debug.atlasDump");
        debugOverlay = reader.boolValue("debug.overlay", false);
        modelsDirectory = reader.string("debug.modelsDir", "models");
        fontPath = reader.optionalString("debug.font");
    }

    public static EngineConfig load() {
        return new EngineConfig(new ConfigReader(loadProperties()));
    }

    private static Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream stream = EngineConfig.class.getResourceAsStream(CONFIG_RESOURCE)) {
            if (stream != null) {
                properties.load(new java.io.InputStreamReader(stream, StandardCharsets.UTF_8));
            } else {
                System.out.println(ConfigReader.WARN_PREFIX + "resource " + CONFIG_RESOURCE
                        + " not found, using built-in defaults");
            }
        } catch (IOException e) {
            System.out.println(ConfigReader.WARN_PREFIX + "failed to read " + CONFIG_RESOURCE + ": " + e.getMessage());
        }
        return properties;
    }
}
