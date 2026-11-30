package monospace;

import org.joml.Vector3f;

/**
 * Материал объекта: базовый цвет или текстура плюс свойства излучения.
 * Объект считается источником света, если emissiveIntensity больше нуля:
 * тогда он светится цветом emissiveColor.
 */
public class Material {
    // Цвет, используемый, когда текстура не назначена.
    private final Vector3f color = new Vector3f(1.0f, 1.0f, 1.0f);
    private Texture texture; // может быть null — тогда рисуем сплошным цветом

    private final Vector3f emissiveColor = new Vector3f(0.0f, 0.0f, 0.0f);
    private float emissiveIntensity = 0.0f;

    public Vector3f color() {
        return color;
    }

    public Material setColor(float r, float g, float b) {
        color.set(r, g, b);
        return this;
    }

    public Texture texture() {
        return texture;
    }

    public Material setTexture(Texture texture) {
        this.texture = texture;
        return this;
    }

    public Vector3f emissiveColor() {
        return emissiveColor;
    }

    public float emissiveIntensity() {
        return emissiveIntensity;
    }

    public Material setEmissive(float r, float g, float b, float intensity) {
        emissiveColor.set(r, g, b);
        emissiveIntensity = intensity;
        return this;
    }

    // Передаёт параметры материала в шейдер: текстуру на юнит 0 или сплошной
    // цвет, а также цвет и интенсивность излучения.
    public void apply(Shader shader) {
        if (texture != null) {
            texture.bind(0);
            shader.setInt("uHasTexture", 1);
            shader.setInt("uTexture", 0);
        } else {
            shader.setInt("uHasTexture", 0);
            shader.setVector3f("uColor", color);
        }
        shader.setVector3f("uEmissive", emissiveColor);
        shader.setFloat("uEmissiveIntensity", emissiveIntensity);
    }

    // Освобождает текстуру. Вызывается при уничтожении ресурсов сцены.
    public void destroy() {
        if (texture != null) {
            texture.destroy();
            texture = null;
        }
    }
}
