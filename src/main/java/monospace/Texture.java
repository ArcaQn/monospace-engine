package monospace;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Текстура OpenGL, загруженная через STB (PNG/JPG и другие форматы).
 * Изображение загружается в видеопамять один раз, память CPU освобождается сразу.
 */
public class Texture {
    private final int id;

    private Texture(int id) {
        this.id = id;
    }

    // Идентификатор текстуры OpenGL — нужен для привязки к текстурному юниту вручную.
    public int id() {
        return id;
    }

    // Загрузка из ресурса на classpath (например, "/textures/stone.png").
    public static Texture fromResource(String resourcePath) throws IOException {
        try (InputStream stream = Texture.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                throw new IOException("Texture not found: " + resourcePath);
            }
            return fromMemory(stream.readAllBytes());
        }
    }

    // Загрузка из сжатых байтов изображения (PNG/JPG). Используется для
    // встроенных текстур GLB и для файлов, прочитанных с диска.
    public static Texture fromMemory(byte[] bytes) {
        // Вход для STB копируем в прямую (direct) память: передавать heap-буфер
        // нативному коду нельзя — GC может сдвинуть массив и уронить драйвер.
        ByteBuffer input = MemoryUtil.memAlloc(bytes.length);
        input.put(bytes).flip();
        try {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer width = stack.mallocInt(1);
                IntBuffer height = stack.mallocInt(1);
                IntBuffer channels = stack.mallocInt(1);

                // Просим 4 компонента (RGBA), чтобы не зависеть от числа каналов в файле.
                ByteBuffer image = STBImage.stbi_load_from_memory(input, width, height, channels, 4);
                if (image == null) {
                    throw new IllegalStateException("Failed to load texture: " + STBImage.stbi_failure_reason());
                }

                try {
                    return create(image, width.get(0), height.get(0));
                } finally {
                    STBImage.stbi_image_free(image);
                }
            }
        } finally {
            MemoryUtil.memFree(input);
        }
    }

    // Загрузка из готовых пикселей RGBA (без сжатия) — для процедурных текстур.
    public static Texture fromRgba(int width, int height, byte[] rgba) {
        // Копируем пиксели в прямую (direct) память: glTexImage2D читает их нативно.
        ByteBuffer buffer = MemoryUtil.memAlloc(rgba.length);
        buffer.put(rgba).flip();
        try {
            return create(buffer, width, height);
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    // Загружает пиксели в видеопамять и настраивает параметры фильтрации.
    private static Texture create(ByteBuffer image, int width, int height) {
        int id = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);

        // Повторение текстуры за границами UV и плавная фильтрация с мипмапами.
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, image);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);

        return new Texture(id);
    }

    // Привязывает текстуру к указанному текстурному юниту (0, 1, ...).
    public void bind(int unit) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
    }

    // Меняет фильтры текстуры (например, NEAREST для чёткого ASCII-атласа без размытия).
    public void setFilters(int minFilter, int magFilter) {
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, minFilter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, magFilter);
    }

    public void destroy() {
        GL11.glDeleteTextures(id);
    }
}
