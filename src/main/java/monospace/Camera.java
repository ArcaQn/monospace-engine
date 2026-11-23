package monospace;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Орбитальная камера: смотрит на точку {@code target} (центр куба) и вращается вокруг неё.
 * Матрицы пересчитываются только при изменении параметров и хранятся готовыми.
 */
public class Camera {

    // Вертикальный угол обзора 60° — привычная «человеческая» перспектива.
    private static final float FIELD_OF_VIEW = (float) Math.toRadians(60.0);
    private static final float NEAR_PLANE = 0.1f;
    private static final float FAR_PLANE = 100.0f;

    // Ближе/дальше колесо камеру не пустит: иначе она влетает внутрь куба или теряется.
    private static final float MIN_DISTANCE = 1.5f;
    private static final float MAX_DISTANCE = 20.0f;

    // Чуть меньше 90°: ровно в зените up-вектор камеры вырождается и lookAt ломается.
    private static final float MAX_PITCH = (float) Math.toRadians(89.0);

    // Сколько радиан поворота даёт один пиксель движения мыши.
    private static final float MOUSE_SENSITIVITY = 0.005f;
    // Множитель приближения на один «щелчок» колеса.
    private static final float ZOOM_SENSITIVITY = 0.15f;

    private final Vector3f target = new Vector3f(0.0f, 0.0f, 0.0f);
    private final Vector3f position = new Vector3f();
    private final Vector3f up = new Vector3f(0.0f, 1.0f, 0.0f);

    private final Matrix4f viewMatrix = new Matrix4f();
    private final Matrix4f projectionMatrix = new Matrix4f();

    private float yaw = 0.0f;                            // поворот вокруг вертикальной оси
    private float pitch = (float) Math.toRadians(20.0);  // наклон над горизонтом
    private float distance = 3.0f;                       // расстояние до центра
    private float aspect = 1.0f;                         // ширина / высота framebuffer

    public Camera() {
        updateViewMatrix();
        updateProjectionMatrix();
    }

    public void setAspect(float width, float height) {
        // Защита от нулевой/отрицательной высоты (окно свернули): иначе делим на ноль
        // и перспективная матрица получает бесконечность.
        if (width <= 0.0f)
            width = 1.0f;
        if (height <= 0.0f)
            height = 1.0f;

        aspect = width / height;
        updateProjectionMatrix();
    }

    // Смещение мыши в пикселях с зажатой ЛКМ.
    public void orbit(double deltaX, double deltaY) {
        // «Хватаем» объект мышью: он вращается вслед за курсором, поэтому
        // камера облетает его в противоположную сторону.
        yaw -= (float) deltaX * MOUSE_SENSITIVITY;
        // Курсор вниз даёт положительный deltaY — камера при этом поднимается.
        pitch += (float) deltaY * MOUSE_SENSITIVITY;
        pitch = Math.max(-MAX_PITCH, Math.min(MAX_PITCH, pitch));

        updateViewMatrix();
    }

    // Прокрутка колеса: положительное значение — приближение.
    public void zoom(double scrollY) {
        distance *= (float) Math.exp(-scrollY * ZOOM_SENSITIVITY);
        distance = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, distance));

        updateViewMatrix();
    }

    public Matrix4fc viewMatrix() {
        return viewMatrix;
    }

    public Matrix4fc projectionMatrix() {
        return projectionMatrix;
    }

    private void updateViewMatrix() {
        // Сферические координаты вокруг target: yaw — азимут, pitch — высота над горизонтом.
        position.set(
                target.x + distance * (float) (Math.cos(pitch) * Math.sin(yaw)),
                target.y + distance * (float) Math.sin(pitch),
                target.z + distance * (float) (Math.cos(pitch) * Math.cos(yaw))
        );

        // lookAt строит view-матрицу: переносит мир в систему координат камеры.
        viewMatrix.identity().lookAt(position, target, up);
    }

    private void updateProjectionMatrix() {
        // perspective: дальние объекты меньше; aspect = ширина/высота не даёт
        // картинке растягиваться при изменении размеров окна.
        projectionMatrix.identity().perspective(FIELD_OF_VIEW, aspect, NEAR_PLANE, FAR_PLANE);
    }
}
