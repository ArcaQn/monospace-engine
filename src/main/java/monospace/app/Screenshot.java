package monospace.app;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

import javax.imageio.ImageIO;

import static org.lwjgl.opengl.GL11.GL_BACK;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glReadBuffer;
import static org.lwjgl.opengl.GL11.glReadPixels;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memFree;

/**
 * Сохранение кадра в PNG.
 *
 * Нужно для проверки результата «вслепую»: пиксели читаются из текущего
 * буфера и сохраняются на диск. Строки переворачиваются, потому что OpenGL
 * считает начало координат снизу, а изображения — сверху.
 */
final class Screenshot {

    private Screenshot() {
    }

    static void save(String path, int width, int height) {
        ByteBuffer pixels = memAlloc(width * height * 4);
        try {
            glReadBuffer(GL_BACK);
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels);

            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int i = (y * width + x) * 4;
                    int r = pixels.get(i) & 0xFF;
                    int g = pixels.get(i + 1) & 0xFF;
                    int b = pixels.get(i + 2) & 0xFF;
                    image.setRGB(x, height - 1 - y, (0xFF << 24) | (r << 16) | (g << 8) | b);
                }
            }

            ImageIO.write(image, "png", new File(path));
            System.out.println("Screenshot saved: " + path);
        } catch (IOException e) {
            System.err.println("Failed to save screenshot: " + e.getMessage());
        } finally {
            memFree(pixels);
        }
    }
}
