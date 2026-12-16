package monospace.render;

import monospace.gfx.Texture;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;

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
    private final String fontPath;
    private final String dumpPath;

    public GlyphAtlas(String fontPath, String dumpPath) {
        this.fontPath = fontPath;
        this.dumpPath = dumpPath;
        this.texture = build();
    }

    public Texture texture() {
        return texture;
    }

    public void destroy() {
        texture.destroy();
    }

    // Пытается загрузить JetBrains Mono (путь можно переопределить -Dmonospace.font=...),
    // иначе ищет установленный шрифт по имени и откатывается на системный Monospaced.
    private Font loadFont(float size) {
        if (fontPath != null) {
            Font custom = loadFontFile(fontPath, size);
            if (custom != null) {
                return custom;
            }
        } else {
            // Запасной вариант для Windows: шрифт мог быть установлен только
            // для текущего пользователя и не попасть в общий каталог Fonts.
            String localAppData = System.getenv("LOCALAPPDATA");
            String[] candidates = {
                    (localAppData != null ? localAppData : "") + "\\Microsoft\\Windows\\Fonts\\JetBrainsMono-Regular.ttf",
                    "C:\\Windows\\Fonts\\JetBrainsMono-Regular.ttf"
            };
            for (String path : candidates) {
                Font font = loadFontFile(path, size);
                if (font != null) {
                    return font;
                }
            }
        }

        Font installed = findInstalledJetBrainsMono(size);
        if (installed != null) {
            return installed;
        }
        return new Font(Font.MONOSPACED, Font.PLAIN, (int) size);
    }

    // AWT находит установленные шрифты через системный каталог (fontconfig
    // в Linux, реестр в Windows), поэтому отдельные пути для каждой ОС не нужны.
    private Font findInstalledJetBrainsMono(float size) {
        for (String family : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
            // Сравниваем без пробелов: шрифт может называться
            // «JetBrains Mono» или «JetBrainsMono Nerd Font».
            String normalized = family.toLowerCase(Locale.ROOT).replace(" ", "");
            if (normalized.contains("jetbrainsmono")) {
                return new Font(family, Font.PLAIN, (int) size);
            }
        }
        return null;
    }

    private Font loadFontFile(String path, float size) {
        File file = new File(path);
        if (!file.isFile()) {
            return null;
        }
        try {
            return Font.createFont(Font.TRUETYPE_FONT, file).deriveFont(Font.PLAIN, size);
        } catch (Exception e) {
            // Битый или неподдерживаемый файл — пробуем следующий вариант.
            return null;
        }
    }

    // Рисует символ по его реальному контуру, а не по метрикам шрифта.
    // Обычная отрисовка по baseline/advance оставляет у каждого знака свой отступ
    // ('.' — точка внизу, '@' — во всю высоту), из-за чего в сетке символы
    // казались смещёнными, а крупные — слипались с соседями.
    // Здесь контур центрируется в ячейке и при необходимости уменьшается.
    private void drawNormalized(Graphics2D target, char ch, int cellX, int usable) {
        int probe = 256;
        BufferedImage tmp = new BufferedImage(probe, probe, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = tmp.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.setFont(loadFont(160));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(String.valueOf(ch), 48, 40 + fm.getAscent());
        } finally {
            g.dispose();
        }

        // Границы реально закрашенных пикселей.
        int minX = probe, minY = probe, maxX = -1, maxY = -1;
        for (int y = 0; y < probe; y++) {
            for (int x = 0; x < probe; x++) {
                if ((tmp.getRGB(x, y) >>> 24) > 8) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < 0) {
            return; // пустой контур — рисовать нечего
        }

        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        // Вписываем в поле ячейки, но не увеличиваем: иначе '.' раздувался бы в пятно.
        float scale = Math.min((float) usable / bw, (float) usable / bh);
        if (scale > 1.0f) {
            scale = 1.0f;
        }
        int dw = Math.max(1, Math.round(bw * scale));
        int dh = Math.max(1, Math.round(bh * scale));
        int dx = cellX + (GLYPH_SIZE - dw) / 2;
        int dy = (GLYPH_SIZE - dh) / 2;
        target.drawImage(tmp, dx, dy, dx + dw, dy + dh, minX, minY, maxX + 1, maxY + 1, null);
    }

    private Texture build() {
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
            for (int i = 0; i < CHARS.length(); i++) {
                drawNormalized(g, CHARS.charAt(i), i * GLYPH_SIZE, usable);
            }
        } finally {
            g.dispose();
        }

        // Отладка: -Dmonospace.atlas=path.png сохраняет атлас для проверки глазами.
        if (dumpPath != null) {
            try {
                javax.imageio.ImageIO.write(image, "png", new File(dumpPath));
            } catch (Exception e) {
                System.out.println("Atlas dump failed: " + e.getMessage());
            }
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
