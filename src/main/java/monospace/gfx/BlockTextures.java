package monospace.gfx;

import monospace.world.block.BlockType;

import java.io.IOException;

import org.lwjgl.opengl.GL11;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Текстуры блоков: файл из resources или заглушка.
 *
 * Заглушка — тоже настоящая текстура ({@code textures/blocks/placeholder.png}),
 * а не цвет: так недостающая картинка видна сразу и одинаково во всех режимах
 * отображения. Если нет самой заглушки, движок не запускается — это ошибка
 * сборки ресурсов, а не ситуация, которую можно тихо пережить.
 */
public final class BlockTextures {

    public static final String PLACEHOLDER_PATH = "textures/blocks/placeholder.png";

    // Предупреждение печатаем один раз на путь: материалы блоков запрашивают
    // и чанки, и призрак блока, иначе консоль повторяла бы одно и то же.
    private static final Set<String> reportedMissing = new HashSet<>();

    // Байты заглушки читаются один раз; текстура создаётся на каждый материал.
    private static byte[] placeholderBytes;

    private BlockTextures() {
    }

    // Возвращает текстуру блока: файл, а при его отсутствии — заглушку.
    public static Texture load(BlockType type) {
        String path = type.texturePath();
        if (path == null) {
            return placeholder();
        }

        byte[] bytes = readResource(path);
        if (bytes == null) {
            if (reportedMissing.add(path)) {
                System.out.println("Texture not found: " + path
                        + " (block " + type.name() + "), using placeholder");
            }
            return placeholder();
        }

        try {
            return pixelCrisp(Texture.fromMemory(bytes));
        } catch (RuntimeException e) {
            System.out.println("Failed to load " + path + ": " + e.getMessage()
                    + ", using placeholder");
            return placeholder();
        }
    }

    public static Texture placeholder() {
        return pixelCrisp(Texture.fromMemory(placeholderBytes()));
    }

    /**
     * Проверка обязательного ресурса при запуске. Вызывается до создания сцены,
     * чтобы отсутствие заглушки остановило движок с понятным сообщением,
     * а не проявилось позже как чёрные блоки.
     */
    public static void verifyPlaceholder() {
        placeholderBytes();
    }

    private static byte[] placeholderBytes() {
        if (placeholderBytes == null) {
            placeholderBytes = readResource(PLACEHOLDER_PATH);
            if (placeholderBytes == null) {
                throw new IllegalStateException(
                        "Placeholder texture is missing: " + PLACEHOLDER_PATH);
            }
        }
        return placeholderBytes;
    }

    // Блоки рисуются пиксель-артом: NEAREST не размывает тексели.
    // Мипмапы оставляем, чтобы далёкие блоки не мерцали мелкой рябью.
    private static Texture pixelCrisp(Texture texture) {
        texture.setFilters(GL11.GL_NEAREST_MIPMAP_LINEAR, GL11.GL_NEAREST);
        return texture;
    }

    private static byte[] readResource(String path) {
        try (InputStream stream = BlockTextures.class.getClassLoader().getResourceAsStream(path)) {
            return stream == null ? null : stream.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }
}
