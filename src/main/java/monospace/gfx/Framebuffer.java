package monospace.gfx;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Промежуточный буфер кадра (FBO): цветовая текстура с мипмапами + буфер глубины.
 * В ASCII-режиме сцена рисуется сюда, затем по текстуре считается средняя яркость
 * ячеек (мип-уровни дают усреднение «почти бесплатно»).
 */
public class Framebuffer {
    private int fbo;
    private int colorTexture;
    private int depthTexture;
    private int width;
    private int height;

    public Framebuffer(int width, int height) {
        resize(width, height);
    }

    public void resize(int width, int height) {
        if (fbo != 0 && this.width == width && this.height == height) {
            return;
        }
        destroy();
        this.width = width;
        this.height = height;

        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);

        // Цветовая текстура с мипмапами: по ним считается средняя яркость ячейки ASCII.
        colorTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, colorTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, colorTexture, 0);

        // Глубина хранится текстурой, а не renderbuffer: ASCII-проход читает её,
        // чтобы определить расстояние до поверхности и плавно погасить далёкие символы.
        depthTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, depthTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, width, height, 0,
                GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depthTexture, 0);

        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Framebuffer is not complete");
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    public void bind() {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, width, height);
    }

    public int colorTexture() {
        return colorTexture;
    }

    // Текстура глубины — нужна ASCII-проходу для затухания по расстоянию.
    public int depthTexture() {
        return depthTexture;
    }

    public void generateMipmaps() {
        glBindTexture(GL_TEXTURE_2D, colorTexture);
        glGenerateMipmap(GL_TEXTURE_2D);
    }

    public void destroy() {
        if (colorTexture != 0) {
            glDeleteTextures(colorTexture);
            colorTexture = 0;
        }
        if (depthTexture != 0) {
            glDeleteTextures(depthTexture);
            depthTexture = 0;
        }
        if (fbo != 0) {
            glDeleteFramebuffers(fbo);
            fbo = 0;
        }
    }
}
