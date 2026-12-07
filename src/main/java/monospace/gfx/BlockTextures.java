package monospace.gfx;

import monospace.world.block.BlockType;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Текстуры блоков: файл из resources или заглушка.
 *
 * У каждого типа блока есть либо путь к картинке, либо заглушка — сплошной
 * цвет блока. Благодаря этому материал всегда с текстурой, и рендеринг не
 * различает «блок с картинкой» и «блок без неё».
 *
 * Файлы ищутся в каталоге ресурсов, например {@code textures/blocks/stone.png}.
 * Если файла нет, в консоль печатается предупреждение и берётся заглушка:
 * игра продолжает работать, а не падает из-за отсутствующей картинки.
 */
public final class BlockTextures {

    // Предупреждение печатаем один раз на путь: материалы блоков запрашивают
    // и чанки, и призрак блока, иначе консоль повторяла бы одно и то же.
    private static final Set<String> reportedMissing = new HashSet<>();

    private BlockTextures() {
    }

    // Возвращает текстуру блока: файл, а при его отсутствии — заглушку.
    public static Texture load(BlockType type) {
        String path = type.texturePath();
        if (path == null) {
            return placeholder(type);
        }

        byte[] bytes = readResource(path);
        if (bytes == null) {
            if (reportedMissing.add(path)) {
                System.out.println("Texture not found: " + path
                        + " (block " + type.name() + "), using placeholder");
            }
            return placeholder(type);
        }

        try {
            return Texture.fromMemory(bytes);
        } catch (RuntimeException e) {
            System.out.println("Failed to load " + path + ": " + e.getMessage()
                    + ", using placeholder");
            return placeholder(type);
        }
    }

    // Заглушка: сплошной цвет блока без узора. Размер 1x1 — цвет один на всю грань.
    static Texture placeholder(BlockType type) {
        byte[] rgba = {
                toByte(type.red()), toByte(type.green()), toByte(type.blue()), (byte) 255
        };
        return Texture.fromRgba(1, 1, rgba);
    }

    private static byte[] readResource(String path) {
        try (InputStream stream = BlockTextures.class.getClassLoader().getResourceAsStream(path)) {
            return stream == null ? null : stream.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    private static byte toByte(float value) {
        int scaled = Math.round(value * 255.0f);
        return (byte) Math.max(0, Math.min(255, scaled));
    }
}
