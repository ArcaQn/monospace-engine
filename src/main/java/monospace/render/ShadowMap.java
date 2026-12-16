package monospace.render;

import monospace.gfx.Shader;
import monospace.scene.DirectionalLight;
import monospace.scene.GameObject;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Карта теней (shadow mapping) для направленного света.
 * Сцена рисуется с позиции света в depth-текстуру; во фрагментном шейдере
 * глубина фрагмента сравнивается с этим буфером — так появляется тень.
 */
public class ShadowMap {
    // Размер карты теней задаётся конфигом (render.shadowMapSize).
    private final int size;

    private final int fbo;
    private final int depthTexture;

    private final Matrix4f lightView = new Matrix4f();
    private final Matrix4f lightProjection = new Matrix4f();
    private final Matrix4f lightViewProjection = new Matrix4f();

    private final Vector3f center = new Vector3f();
    private final Vector3f lightPosition = new Vector3f();
    private final Vector3f up = new Vector3f(0.0f, 1.0f, 0.0f);

    public ShadowMap(int size) {
        this.size = size;
        fbo = glGenFramebuffers();
        depthTexture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, depthTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, size, size, 0,
                GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        // За границами карты считаем, что свет виден (белая рамка) — иначе по краям
        // появлялась бы ложная тень.
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_BORDER);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_BORDER);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer border = stack.floats(1f, 1f, 1f, 1f);
            glTexParameterfv(GL_TEXTURE_2D, GL_TEXTURE_BORDER_COLOR, border);
        }
        glBindTexture(GL_TEXTURE_2D, 0);

        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depthTexture, 0);
        // Теневому проходу нужен только буфер глубины, цвета нет.
        GL11.glDrawBuffer(GL_NONE);
        GL11.glReadBuffer(GL_NONE);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Shadow framebuffer is not complete");
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    public int depthTexture() {
        return depthTexture;
    }

    public Matrix4f lightViewProjection() {
        return lightViewProjection;
    }

    // Пересчитывает матрицу света по текущим границам сцены.
    // Вызывается каждый кадр, поэтому тени верны при движении камеры и объектов.
    public void update(DirectionalLight light, List<GameObject> objects) {
        if (objects.isEmpty()) {
            return;
        }

        // Объединённый AABB всех объектов в мировых координатах.
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (GameObject object : objects) {
            if (object.mesh() == null) continue;
            float[] b = object.mesh().worldBounds(object.worldMatrix());
            minX = Math.min(minX, b[0]); minY = Math.min(minY, b[1]); minZ = Math.min(minZ, b[2]);
            maxX = Math.max(maxX, b[3]); maxY = Math.max(maxY, b[4]); maxZ = Math.max(maxZ, b[5]);
        }
        if (minX > maxX) return;

        center.set((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f);
        float radius = 0.5f * (float) Math.sqrt(
                (maxX - minX) * (maxX - minX) + (maxY - minY) * (maxY - minY) + (maxZ - minZ) * (maxZ - minZ));
        radius = Math.max(radius, 1.0f);

        // Ставим «камеру света» далеко позади сцены и смотрим в её центр.
        float distance = radius * 2.5f;
        lightPosition.set(light.direction).mul(-distance).add(center);

        // Если свет смотрит строго вниз/вверх, up-вектор вырождается — подстраховка.
        if (Math.abs(light.direction.y) > 0.99f) {
            up.set(0.0f, 0.0f, 1.0f);
        } else {
            up.set(0.0f, 1.0f, 0.0f);
        }

        lightView.identity().lookAt(lightPosition, center, up);
        // Ортографическая проекция: у направленного света лучи параллельны, нет перспективы.
        lightProjection.identity().ortho(-radius, radius, -radius, radius,
                0.1f, distance + radius * 2.0f);
        lightViewProjection.set(lightProjection).mul(lightView);
    }

    // Рисует сцену в карту глубины с позиции света.
    public void render(Shader shadowShader, List<GameObject> objects) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, size, size);
        glClear(GL_DEPTH_BUFFER_BIT);
        glEnable(GL_DEPTH_TEST);
        // Смещение полигонов убирает «акне» (самозатенение поверхности).
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(2.0f, 4.0f);

        shadowShader.bind();
        shadowShader.setMatrix4("uLightViewProjection", lightViewProjection);
        for (GameObject object : objects) {
            if (object.mesh() == null) continue;
            shadowShader.setMatrix4("uModel", object.worldMatrix());
            object.mesh().draw();
        }
        shadowShader.unbind();

        glDisable(GL_POLYGON_OFFSET_FILL);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    public void cleanup() {
        glDeleteTextures(depthTexture);
        glDeleteFramebuffers(fbo);
    }
}
