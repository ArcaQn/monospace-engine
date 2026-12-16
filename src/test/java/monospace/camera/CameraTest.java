package monospace.camera;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки угла обзора: по умолчанию 60°, а настройка действительно
 * влияет на перспективную матрицу.
 */
class CameraTest {

    private static final float EPSILON = 1e-5f;

    @Test
    void defaultFovIsSixtyDegrees() {
        Camera camera = new Camera(false);
        // При aspect = 1 элемент m11 перспективной матрицы равен 1 / tan(fov / 2).
        float expected = 1.0f / (float) Math.tan(Math.toRadians(60.0) / 2.0);
        assertEquals(expected, camera.projectionMatrix().m11(), EPSILON);
    }

    @Test
    void widerFovShrinksProjectionScale() {
        Camera narrow = new Camera(false, 40.0f);
        Camera wide = new Camera(false, 90.0f);
        assertTrue(wide.projectionMatrix().m11() < narrow.projectionMatrix().m11());
    }
}
