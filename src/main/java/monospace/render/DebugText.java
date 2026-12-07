package monospace.render;

import monospace.gfx.Texture;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Текстовая панель отладочной информации.
 *
 * Текст рисуется средствами Java2D в картинку и загружается в текстуру.
 * Пересобирается только когда меняются строки, поэтому панель ничего не стоит
 * в обычных кадрах. Строки переворачиваются при загрузке: OpenGL читает
 * пиксели снизу вверх, а изображение строится сверху вниз.
 */
public final class DebugText {

    private static final int PADDING = 8;
    private static final int FONT_SIZE = 16;

    private Texture texture;
    private int width;
    private int height;

    public Texture texture() {
        return texture;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public void update(List<String> lines) {
        if (lines.isEmpty()) {
            return;
        }

        Font font = new Font(Font.MONOSPACED, Font.PLAIN, FONT_SIZE);
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D probeGraphics = probe.createGraphics();
        probeGraphics.setFont(font);
        FontMetrics metrics = probeGraphics.getFontMetrics();
        probeGraphics.dispose();

        int textWidth = 0;
        for (String line : lines) {
            textWidth = Math.max(textWidth, metrics.stringWidth(line));
        }
        int lineHeight = metrics.getHeight();
        int imageWidth = textWidth + PADDING * 2;
        int imageHeight = lines.size() * lineHeight + PADDING * 2;

        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        // Полупрозрачная подложка, чтобы текст читался на любом фоне.
        graphics.setColor(new Color(0, 0, 0, 160));
        graphics.fillRect(0, 0, imageWidth, imageHeight);
        graphics.setColor(Color.WHITE);
        graphics.setFont(font);

        int baseline = PADDING + metrics.getAscent();
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(lines.get(i), PADDING, baseline + i * lineHeight);
        }
        graphics.dispose();

        byte[] rgba = new byte[imageWidth * imageHeight * 4];
        for (int y = 0; y < imageHeight; y++) {
            for (int x = 0; x < imageWidth; x++) {
                int argb = image.getRGB(x, imageHeight - 1 - y);
                int index = (y * imageWidth + x) * 4;
                rgba[index] = (byte) ((argb >> 16) & 0xFF);
                rgba[index + 1] = (byte) ((argb >> 8) & 0xFF);
                rgba[index + 2] = (byte) (argb & 0xFF);
                rgba[index + 3] = (byte) ((argb >> 24) & 0xFF);
            }
        }

        Texture created = Texture.fromRgba(imageWidth, imageHeight, rgba);
        if (texture != null) {
            texture.destroy();
        }
        texture = created;
        width = imageWidth;
        height = imageHeight;
    }
}
