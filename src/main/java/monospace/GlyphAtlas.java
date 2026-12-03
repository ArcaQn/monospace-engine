package monospace;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_LINEAR_MIPMAP_LINEAR;

/**
 * Генерирует атлас символов для ASCII-рендеринга через java.awt:
 * одна строка из 10 глифов ". : - = + * # % @" (от «светлого» к «плотному»),
 * каждый в своей ячейке. Атлас возвращается как текстура OpenGL — белый глиф
 * на прозрачном фоне, поэтому в шейдере берём alpha-канал как «маску символа».
 */
public class GlyphAtlas {
    public static final String CHARS = ".:-=+*#%@";
    // Ячейка атласа крупная: запас качества нужен, чтобы мип-уровни оставались
    // гладкими при мелких размерах символа на экране.
    private static final int GLYPH_SIZE = 128;
    // Поле вокруг глифа внутри ячейки. Нужно по двум причинам:
    // 1) штрихи не касаются границ, поэтому билинейная фильтрация и мип-уровни
    //    не «подмешивают» соседний символ (раньше глифы накладывались друг на друга);
    // 2) высокие символы (#, %, @) не обрезаются по краям ячейки.
    private static final int GLYPH_MARGIN = 20;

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

    // Подбирает размер шрифта так, чтобы символ целиком помещался в ячейку:
    // и по высоте (ascent + descent), и по ширине. Иначе высокие глифы обрезаются.
    private static Font fitFont(Graphics2D g, int usable) {
        int size = usable;
        Font font = loadFont(size);
        while (size > 6) {
            FontMetrics m = g.getFontMetrics(font);
            boolean fitsHeight = m.getAscent() + m.getDescent() <= usable;
            boolean fitsWidth = m.stringWidth("W") <= usable;
            if (fitsHeight && fitsWidth) {
                break;
            }
            size--;
            font = loadFont(size);
        }
        return font;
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

            int usable = GLYPH_SIZE - GLYPH_MARGIN * 2;
            Font font = fitFont(g, usable);
            g.setFont(font);
            FontMetrics metrics = g.getFontMetrics();

            for (int i = 0; i < CHARS.length(); i++) {
                String s = String.valueOf(CHARS.charAt(i));
                int charWidth = metrics.stringWidth(s);
                // Центрируем символ внутри поля ячейки (а не всей ячейки).
                int x = i * GLYPH_SIZE + (GLYPH_SIZE - charWidth) / 2;
                int y = GLYPH_MARGIN + (usable + metrics.getAscent() - metrics.getDescent()) / 2;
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
        // Мипмапы дают гладкое уменьшение символа (без «ряби» на мелких размерах),
        // а поле вокруг глифа не даёт уровням смешать соседние символы.
        texture.setFilters(GL_LINEAR_MIPMAP_LINEAR, GL_LINEAR);
        // Без GL_CLAMP_TO_EDGE последняя ячейка '@' при выборке у края атласа
        // заворачивалась на первую '.', и символы «накладывались».
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return texture;
    }
}
