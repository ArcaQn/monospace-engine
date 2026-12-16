package monospace.scene;

import org.joml.Vector3f;

/**
 * Точечный источник света: позиция, цвет и яркость.
 * Используется и как явная «лампа» в сцене, и как модель для светящихся объектов.
 */
public class Light {
    public final Vector3f position = new Vector3f();
    public final Vector3f color = new Vector3f(1.0f, 1.0f, 1.0f);
    public float intensity = 1.0f;

    public Light() {
    }

    public Light(float x, float y, float z, float r, float g, float b, float intensity) {
        position.set(x, y, z);
        color.set(r, g, b);
        this.intensity = intensity;
    }

    public Light setPosition(float x, float y, float z) {
        position.set(x, y, z);
        return this;
    }

    public Light setColor(float r, float g, float b) {
        color.set(r, g, b);
        return this;
    }

    public Light setIntensity(float intensity) {
        this.intensity = intensity;
        return this;
    }
}
