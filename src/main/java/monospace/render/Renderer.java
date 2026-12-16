package monospace.render;

import monospace.camera.Camera;
import monospace.config.EngineConfig;
import monospace.gfx.Framebuffer;
import monospace.gfx.Material;
import monospace.gfx.Shader;
import monospace.scene.DirectionalLight;
import monospace.scene.GameObject;
import monospace.scene.Light;
import monospace.scene.Scene;
import monospace.world.SelectionBox;
import monospace.world.WorldEnvironment;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Отвечает за всё рисование: теневой проход, полигональный вывод и ASCII-проход.
 * Окно и ввод его не касаются — оно лишь передаёт сцену, камеру и переключатели.
 */
public class Renderer {

    // Палитры: 0 — выключена, дальше по кругу переключает F4.
    public static final int PALETTE_COUNT = 5;

    private final EngineConfig config;

    private final Shader sceneShader;
    private final Shader asciiShader;
    private final Shader shadowShader;

    private final Framebuffer framebuffer;
    private final GlyphAtlas glyphAtlas;
    private final ShadowMap shadowMap;
    private final SelectionOutline selectionOutline;
    private final int fullscreenVao;

    // Список видимых объектов собирается один раз за кадр и переиспользуется
    // теневым проходом, сбором источников света и основным проходом.
    private final List<GameObject> renderList = new ArrayList<>();
    // Вспомогательный вектор, чтобы не выделять память в каждом кадре.
    private final Vector3f lightPosition = new Vector3f();

    private int width;
    private int height;

    private int paletteIndex = 0;
    private boolean asciiMode;
    private boolean fadeEnabled;
    private int cellSize;

    // Отладочная панель по F5: текст рисуется в текстуру и выводится поверх кадра.
    private final DebugText debugText = new DebugText();
    private Shader debugShader;
    private boolean debugVisible;
    // Версия сцены, для которой уже построена карта теней.
    private long shadowVersion = Long.MIN_VALUE;

    public Renderer(EngineConfig config, int width, int height) throws IOException {
        this.config = config;
        this.width = width;
        this.height = height;
        this.asciiMode = config.asciiEnabled;
        this.fadeEnabled = config.fadeEnabled;
        this.cellSize = config.cellSize;

        sceneShader = Shader.load("/shaders/lit.vert", "/shaders/lit.frag");
        asciiShader = Shader.load("/shaders/fullscreen.vert", "/shaders/ascii.frag");
        shadowShader = Shader.load("/shaders/shadow.vert", "/shaders/shadow.frag");
        debugShader = Shader.load("/shaders/fullscreen.vert", "/shaders/debug.frag");

        framebuffer = new Framebuffer(width, height);
        glyphAtlas = new GlyphAtlas(config.fontPath, config.atlasDumpPath);
        shadowMap = new ShadowMap(config.shadowMapSize);
        selectionOutline = new SelectionOutline();
        fullscreenVao = GL30.glGenVertexArrays();
    }

    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
        framebuffer.resize(width, height);
    }

    // --- Переключатели режимов (вызываются из окна по клавишам) ---

    public boolean asciiMode() {
        return asciiMode;
    }

    public void toggleAsciiMode() {
        asciiMode = !asciiMode;
    }

    // F3 — затухание далёких символов в ASCII-режиме.
    public void toggleFade() {
        fadeEnabled = !fadeEnabled;
    }

    // F5 — отладочная панель поверх кадра.
    public boolean debugVisible() {
        return debugVisible;
    }

    public void toggleDebug() {
        debugVisible = !debugVisible;
    }

    public void setDebugLines(List<String> lines) {
        debugText.update(lines);
    }

    public int paletteIndex() {
        return paletteIndex;
    }

    public boolean fadeEnabled() {
        return fadeEnabled;
    }

    public int cellSize() {
        return cellSize;
    }

    // Z — мельче символ, X — крупнее; границы берутся из конфига.
    public void shrinkCell() {
        cellSize = Math.max(config.minCellSize, cellSize - 1);
    }

    public void growCell() {
        cellSize = Math.min(config.maxCellSize, cellSize + 1);
    }

    public void nextPalette() {
        paletteIndex = (paletteIndex + 1) % PALETTE_COUNT;
    }

    // --- Кадр ---

    public void render(Scene scene, Camera camera, WorldEnvironment environment,
                       SelectionBox selection) {
        // Небо задаётся миром: Classic и Dream выглядят по-разному.
        GL11.glClearColor(environment.clearR(), environment.clearG(),
                environment.clearB(), 0.0f);
        collectVisibleObjects(scene);

        // Теневой проход рисует в 2048x2048, поэтому вьюпорт после него надо вернуть.
        // Тени всегда включены согласно конфигу (render.shadows).
        if (config.shadows) {
            // Карта теней зависит только от сцены и направления света.
            // Камера на неё не влияет, поэтому перерисовываем её лишь при
            // изменении набора объектов (загрузка/выгрузка чанков, эффекты).
            if (scene.version() != shadowVersion) {
                shadowMap.update(scene.sun(), renderList);
                shadowMap.render(shadowShader, renderList);
                GL11.glViewport(0, 0, width, height);
                shadowVersion = scene.version();
            }
        }

        if (asciiMode) {
            renderSceneToFramebuffer(scene, camera);
            renderAsciiPass(framebuffer.colorTexture(), camera, environment);
        } else {
            renderPolygon(scene, camera);
        }

        // Контур выделения рисуется поверх готового кадра и не зависит от того,
        // включён ASCII-режим или полигональный.
        selectionOutline.render(camera, selection);

        if (debugVisible && debugText.texture() != null) {
            drawDebugOverlay();
        }
    }

    // Панель рисуется поверх готового кадра: полноэкранный треугольник, из
    // которого берётся только прямоугольник панели (остальное отбрасывается).
    private void drawDebugOverlay() {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        debugShader.bind();
        debugText.texture().bind(0);
        debugShader.setInt("uText", 0);
        debugShader.setVector2f("uOffset", 0.01f,
                1.0f - debugText.height() / (float) height - 0.01f);
        debugShader.setVector2f("uScale",
                debugText.width() / (float) width,
                debugText.height() / (float) height);

        GL30.glBindVertexArray(fullscreenVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL30.glBindVertexArray(0);

        debugShader.unbind();
        GL11.glDisable(GL11.GL_BLEND);
    }

    private void collectVisibleObjects(Scene scene) {
        renderList.clear();
        scene.forEach(object -> {
            if (object.visible() && object.mesh() != null && object.material() != null) {
                renderList.add(object);
            }
        });
    }

    // ASCII: сначала сцена в FBO с мипмапами, потом полноэкранный проход по ячейкам.
    private void renderSceneToFramebuffer(Scene scene, Camera camera) {
        framebuffer.bind();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        drawObjects(scene, camera);
        framebuffer.generateMipmaps();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private void renderPolygon(Scene scene, Camera camera) {
        GL11.glViewport(0, 0, width, height);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        drawObjects(scene, camera);
    }

    // Рисует все объекты сцены с освещением в текущий framebuffer.
    private void drawObjects(Scene scene, Camera camera) {
        sceneShader.bind();
        sceneShader.setMatrix4("uView", camera.viewMatrix());
        sceneShader.setMatrix4("uProjection", camera.projectionMatrix());
        sceneShader.setVector3f("uAmbient", scene.ambient());
        sceneShader.setVector3f("uCameraPos", camera.position());
        sceneShader.setInt("uPaletteIndex", paletteIndex);

        DirectionalLight sun = scene.sun();
        sceneShader.setInt("uShadowEnabled", config.shadows ? 1 : 0);
        sceneShader.setVector3f("uSunDirection", sun.direction);
        sceneShader.setVector3f("uSunColor", sun.color);
        sceneShader.setFloat("uSunIntensity", sun.intensity);
        sceneShader.setMatrix4("uLightViewProjection", shadowMap.lightViewProjection());
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, shadowMap.depthTexture());
        sceneShader.setInt("uShadowMap", 2);

        applyLights(scene);

        for (GameObject object : renderList) {
            sceneShader.setMatrix4("uModel", object.worldMatrix());
            // Затемнение задаётся объектом: так чанк можно проявлять, не трогая материал.
            sceneShader.setFloat("uTint", object.tint());
            sceneShader.setFloat("uWhiten", object.whiten());
            object.material().apply(sceneShader);
            object.mesh().draw();
        }

        sceneShader.unbind();
    }

    // Источники света: явные лампы сцены плюс светящиеся объекты.
    private void applyLights(Scene scene) {
        int index = 0;

        for (Light light : scene.lights()) {
            if (index >= config.maxLights) break;
            setLight(index++, light.position, light.color, light.intensity);
        }

        for (GameObject object : renderList) {
            if (index >= config.maxLights) break;
            // Светят только те объекты, которым это разрешено: чанки мира
            // исключены, иначе светящийся блок осветил бы всё как одна лампа.
            if (!object.emitsLight()) continue;
            Material material = object.material();
            if (material.emissiveIntensity() <= 0.0f) continue;
            object.worldMatrix().getTranslation(lightPosition);
            setLight(index++, lightPosition, material.emissiveColor(), material.emissiveIntensity());
        }

        sceneShader.setInt("uLightCount", index);
    }

    private void setLight(int index, Vector3f position, Vector3f color, float intensity) {
        sceneShader.setVector3f("uLightPositions[" + index + "]", position);
        sceneShader.setVector3f("uLightColors[" + index + "]", color);
        sceneShader.setFloat("uLightIntensities[" + index + "]", intensity);
    }

    // ASCII-проход: читает текстуру сцены и атлас символов, рисует один треугольник.
    private void renderAsciiPass(int sceneTexture, Camera camera, WorldEnvironment environment) {
        GL11.glViewport(0, 0, width, height);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

        asciiShader.bind();
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneTexture);
        asciiShader.setInt("uScene", 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glyphAtlas.texture().id());
        asciiShader.setInt("uGlyphs", 1);

        asciiShader.setVector2f("uResolution", width, height);
        asciiShader.setVector2f("uWindowRes", width, height);
        asciiShader.setFloat("uCellSize", cellSize);
        asciiShader.setInt("uPaletteIndex", paletteIndex);
        // Число символов берём из атласа, а не константой в шейдере.
        asciiShader.setFloat("uGlyphCount", GlyphAtlas.CHARS.length());

        // На мелких ячейках мипмапы усредняют символ, и он выглядит тусклее —
        // компенсируем яркость обратно пропорционально размеру (с ограничением).
        float smallCellBoost = Math.min(2.0f, Math.max(1.0f, 16.0f / cellSize));
        asciiShader.setFloat("uGlyphGain", config.glyphGain * smallCellBoost);
        asciiShader.setInt("uBackgroundEnabled", config.asciiBackground ? 1 : 0);
        // Небо — цвет очистки кадра: в ASCII-режиме он же заливает пустые ячейки.
        asciiShader.setVector3f("uSkyColor", new Vector3f(environment.clearR(),
                environment.clearG(), environment.clearB()));
        asciiShader.setFloat("uBackgroundDark", config.backgroundDarkness);
        asciiShader.setFloat("uExposure", config.asciiExposure * smallCellBoost);

        // Затухание по расстоянию: глубина сцены на юните 3.
        GL13.glActiveTexture(GL13.GL_TEXTURE3);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, framebuffer.depthTexture());
        asciiShader.setInt("uDepth", 3);
        asciiShader.setVector2f("uNearFar", camera.nearPlane(), camera.farPlane());
        asciiShader.setInt("uFadeEnabled", fadeEnabled ? 1 : 0);
        asciiShader.setFloat("uFadeStart", config.fadeStart);
        asciiShader.setFloat("uFadeEnd", config.fadeEnd);
        asciiShader.setFloat("uFadeIntensity", config.fadeIntensity);

        // Туман: белая дымка по расстоянию и у границ вертикальной секции.
        asciiShader.setInt("uFogEnabled", environment.fogEnabled() ? 1 : 0);
        asciiShader.setVector3f("uFogColor", new Vector3f(environment.fog().r(), environment.fog().g(), environment.fog().b()));
        asciiShader.setFloat("uFogStart", environment.fog().start());
        asciiShader.setFloat("uFogEnd", environment.fog().end());
        asciiShader.setFloat("uFogVertical", environment.fog().vertical());
        asciiShader.setFloat("uCameraY", camera.position().y);

        // Обратная матрица вида-проекции: по глубине ячейки получаем мировую точку,
        // чтобы понять, близко ли она к верхней или нижней границе сектора.
        Matrix4f invViewProj = new Matrix4f(camera.projectionMatrix())
                .mul(camera.viewMatrix())
                .invert();
        asciiShader.setMatrix4("uInvViewProj", invViewProj);

        // Границы загруженной вертикали: у них включается туман, чтобы обрез
        // подгруженных секций не был виден при подъёме или спуске камеры.
        float sectionHeight = environment.sectionHeight();
        float cameraChunkY = (float) Math.floor(camera.position().y / sectionHeight);
        asciiShader.setFloat("uSectionTop",
                (cameraChunkY + environment.loadRadiusY() + 1.0f) * sectionHeight);
        asciiShader.setFloat("uSectionBottom",
                (cameraChunkY - environment.loadRadiusY()) * sectionHeight);

        GL30.glBindVertexArray(fullscreenVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL30.glBindVertexArray(0);
        asciiShader.unbind();
    }

    public void destroy() {
        framebuffer.destroy();
        glyphAtlas.destroy();
        sceneShader.cleanup();
        asciiShader.cleanup();
        shadowShader.cleanup();
        debugShader.cleanup();
        if (debugText.texture() != null) {
            debugText.texture().destroy();
        }
        shadowMap.cleanup();
        selectionOutline.destroy();
        GL30.glDeleteVertexArrays(fullscreenVao);
    }
}
