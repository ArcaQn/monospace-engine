package monospace.scene;

import org.joml.Vector3f;

/**
 * Направленный свет («солнце»): параллельные лучи, только он отбрасывает тени.
 * direction — куда светит свет (нормализованный вектор).
 */
public class DirectionalLight {
    public final Vector3f direction = new Vector3f(-0.45f, -1.0f, -0.55f).normalize();
    public final Vector3f color = new Vector3f(1.0f, 0.97f, 0.92f);
    public float intensity = 1.1f;
}
