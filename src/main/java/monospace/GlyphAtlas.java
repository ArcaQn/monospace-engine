package monospace;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Генерирует атлас символов для ASCII-рендеринга через java.awt:
 * одна строка из 10 глифов ". : - = + * # % @" (от «светлого» к «плотному»),
 * каждый в своей ячейке. Атлас возвращается как текстура OpenGL — белый глиф
 * на прозрачном фоне, поэтому в шейдере берём alpha-канал как «маску символа».
 */
public class GlyphAtlas {
    public static final String CHARS = ".:-=+*#%@";
    private static final int GLYPH_SIZE = 64;
    // Внутренний отступ ячейки: штрихи не касаются границ, поэтому при билинейной
    // фильтрации символ не «протекает» из соседней ячейки атласа.
    private static final int GLYPH_MARGIN = 4;

    private final Texture texture;

    public GlyphAtlas() {
        this.texture = build();
    }

    public Texture texture() {
        return texture;
    }

    public void destroy() {
        texture.destroy();
    }

    // Пытается загрузить JetBrains Mono (путь можно переопределить -Dmonospace.font=...),
    // иначе откатывается на системный Monospaced.
    private static Font loadFont(float size) {
        String customPath = System.getProperty("monospace.font");
        String localAppData = System.getenv("LOCALAPPDATA");
        String[] candidates = customPath != null
                ? new String[] {customPath}
                : new String[] {
                        (localAppData != null ? localAppData : "") + "\\Microsoft\\Windows\\Fonts\\JetBrainsMono-Regular.ttf",
                        "C:\\Windows\\Fonts\\JetBrainsMono-Regular.ttf"
                };
        for (String path : candidates) {
            File file = new File(path);
            if (file.isFile()) {
                try {
                    return Font.createFont(Font.TRUETYPE_FONT, file).deriveFont(Font.PLAIN, size);
                } catch (Exception e) {
                    // пробуем следующий кандидат
                }
            }
        }
        return new Font(Font.MONOSPACED, Font.PLAIN, (int) size);
    }

    private static Texture build() {
        // BufferedImage и шрифты работают и без физического дисплея.
        System.setProperty("java.awt.headless", "true");

        int width = CHARS.length() * GLYPH_SIZE;
        BufferedImage image = new BufferedImage(width, GLYPH_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            // Со сглаживанием — гладкие, не пиксельные глифы.
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.setFont(loadFont(GLYPH_SIZE - GLYPH_MARGIN * 2).deriveFont(Font.BOLD));
            FontMetrics metrics = g.getFontMetrics();
            for (int i = 0; i < CHARS.length(); i++) {
                String s = String.valueOf(CHARS.charAt(i));
                int charWidth = metrics.stringWidth(s);
                // Центрируем символ в его ячейке атласа.
                int x = i * GLYPH_SIZE + (GLYPH_SIZE - charWidth) / 2;
                int y = (GLYPH_SIZE + metrics.getAscent() - metrics.getDescent()) / 2;
                g.drawString(s, x, y);
            }
        } finally {
            g.dispose();
        }

        // Извлекаем RGBA и переворачиваем по вертикали: OpenGL считает низ началом.
        byte[] rgba = new byte[width * GLYPH_SIZE * 4];
        for (int y = 0; y < GLYPH_SIZE; y++) {
            for (int x = 0; x < width; x++) {
                int argb = image.getRGB(x, GLYPH_SIZE - 1 - y);
                int i = (y * width + x) * 4;
                rgba[i] = (byte) (argb >> 16 & 0xFF);
                rgba[i + 1] = (byte) (argb >> 8 & 0xFF);
                rgba[i + 2] = (byte) (argb & 0xFF);
                rgba[i + 3] = (byte) (argb >> 24 & 0xFF);
            }
        }
        Texture texture = Texture.fromRgba(width, GLYPH_SIZE, rgba);
        // Линейная фильтрация без мипмапов: мип-уровни смешивали бы соседние глифы.
        texture.setFilters(org.lwjgl.opengl.GL11.GL_LINEAR, org.lwjgl.opengl.GL11.GL_LINEAR);
        return texture;
    }
}
