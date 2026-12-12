package monospace.camera;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Камера с двумя режимами:
 * ORBIT — режим редактирования: облёт вокруг точки target (мышь, колесо, клавиши);
 * FIRST_PERSON — свободный полёт: камера летит туда, куда смотрит (только клавиши).
 * Матрицы пересчитываются только при изменении параметров и хранятся готовыми.
 */
public class Camera {

    public enum Mode {
        ORBIT,        // режим редактирования
        FIRST_PERSON  // режим от первого лица
    }

    // Вертикальный угол обзора задаётся настройкой camera.fov (в градусах).
    // 60° — привычная «человеческая» перспектива.
    public static final float DEFAULT_FOV_DEGREES = 60.0f;
    private static final float NEAR_PLANE = 0.1f;
    private static final float FAR_PLANE = 100.0f;

    // Ближе/дальше колесо камеру не пустит: иначе она влетает внутрь куба или теряется.
    private static final float MIN_DISTANCE = 1.5f;
    private static final float MAX_DISTANCE = 20.0f;

    // Чуть меньше 90°: ровно в зените up-вектор камеры вырождается и lookAt ломается.
    private static final float MAX_PITCH = (float) Math.toRadians(89.0);

    // Сколько радиан поворота даёт один пиксель движения мыши.
    private static final float ORBIT_SENSITIVITY = 0.005f; // облёт с ЛКМ
    private static final float LOOK_SENSITIVITY  = 0.003f; // обзор в FPS
    // Множитель приближения на один «щелчок» колеса.
    private static final float ZOOM_SENSITIVITY = 0.15f;

    // Скорости заданы в единицах в секунду и градусах в секунду: движение
    // умножается на deltaTime, поэтому от частоты кадров не зависит.
    private static final float MOVE_SPEED = 6.0f;
    private static final float TURN_SPEED = (float) Math.toRadians(90.0);

    // Точка, вокруг которой вращается камера в режиме ORBIT. Клавиши двигают её
    // вместе с камерой, поэтому облёт работает и после перелёта.
    private final Vector3f target = new Vector3f(0.0f, 0.0f, 0.0f);
    // Мировая позиция камеры: в ORBIT считается из target, в FIRST_PERSON — свободная.
    private final Vector3f position = new Vector3f();
    private final Vector3f up = new Vector3f(0.0f, 1.0f, 0.0f);

    // Направления взгляда и «вправо» — пересчитываются из yaw/pitch.
    private final Vector3f lookDirection = new Vector3f();
    private final Vector3f rightDirection = new Vector3f();
    // Временные векторы, чтобы не создавать объекты в каждом кадре.
    private final Vector3f moveDelta = new Vector3f();
    private final Vector3f viewTarget = new Vector3f();

    private final Matrix4f viewMatrix = new Matrix4f();
    private final Matrix4f projectionMatrix = new Matrix4f();

    private Mode mode = Mode.ORBIT;
    private float yaw = 0.0f;                            // поворот вокруг вертикальной оси
    private float pitch = (float) Math.toRadians(20.0);  // наклон над горизонтом
    private float distance = 3.0f;                       // расстояние до центра
    private float aspect = 1.0f;                         // ширина / высота framebuffer
    // Вертикальный угол обзора в радианах: градусы удобнее в конфиге,
    // а JOML ожидает радианы.
    private final float fieldOfView;

    public Camera(boolean startFirstPerson) {
        this(startFirstPerson, DEFAULT_FOV_DEGREES);
    }

    public Camera(boolean startFirstPerson, float fovDegrees) {
        this.fieldOfView = (float) Math.toRadians(fovDegrees);

        // Сначала считаем позицию как в режиме облёта: камера встаёт на расстоянии
        // distance от центра, а направление взгляда уже смотрит в цель.
        updateViewMatrix();
        updateProjectionMatrix();

        if (startFirstPerson) {
            // Переключаемся в полёт без пересчёта позиции — вид не меняется,
            // но дальше камерой управляет только движение, а не орбита.
            mode = Mode.FIRST_PERSON;
            updateViewMatrix();
        }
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
        // В режиме полёта мышь не управляет облётом: редакторские элементы отключены.
        if (mode != Mode.ORBIT)
            return;

        rotate(deltaX, deltaY, ORBIT_SENSITIVITY);
    }

    // Обзор мышью в режиме от первого лица: курсор захвачен, кнопку держать не нужно.
    public void look(double deltaX, double deltaY) {
        if (mode != Mode.FIRST_PERSON)
            return;

        rotate(deltaX, deltaY, LOOK_SENSITIVITY);
    }

    private void rotate(double deltaX, double deltaY, float sensitivity) {
        // И в облёте, и в полёте мышь вправо поворачивает взгляд вправо,
        // поэтому знаки общие: yaw уменьшается.
        yaw -= (float) deltaX * sensitivity;
        // Курсор вниз: в ORBIT камера поднимается, в FIRST_PERSON взгляд опускается.
        pitch += (float) deltaY * sensitivity;
        pitch = Math.max(-MAX_PITCH, Math.min(MAX_PITCH, pitch));

        updateViewMatrix();
    }

    // Прокрутка колеса: положительное значение — приближение.
    public void zoom(double scrollY) {
        // В режиме полёта расстояние облёта не используется.
        if (mode != Mode.ORBIT)
            return;

        distance *= (float) Math.exp(-scrollY * ZOOM_SENSITIVITY);
        distance = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, distance));

        updateViewMatrix();
    }

    // F1: переключение режима. Позиция камеры сохраняется, чтобы картинка не прыгнула.
    public void toggleMode() {
        if (mode == Mode.ORBIT) {
            // position уже указывает на камеру облёта — с этой точки продолжаем полёт.
            mode = Mode.FIRST_PERSON;
        } else {
            // Возвращаемся к облёту вокруг target с текущими yaw/pitch/distance.
            mode = Mode.ORBIT;
            updateViewMatrix();
        }
    }

    public Mode mode() {
        return mode;
    }

    // Мировая позиция камеры — нужна для расчёта бликов (вектор взгляда).
    public Vector3f position() {
        return position;
    }

    // Поза нужна системе миров: при уходе из мира она сохраняется,
    // а при возврате восстанавливается.
    public PlayerPose pose() {
        return new PlayerPose(position.x, position.y, position.z, yaw, pitch);
    }

    public void setPose(PlayerPose pose) {
        position.set(pose.x(), pose.y(), pose.z());
        yaw = pose.yaw();
        pitch = pose.pitch();
        mode = Mode.FIRST_PERSON;
        updateViewMatrix();
    }

    // Направление взгляда — нужно для трассировки луча при взаимодействии с блоками.
    public Vector3f lookDirection() {
        return lookDirection;
    }

    /**
     * Двигает камеру за один кадр. turn/forward/strafe/vertical — -1, 0 или 1
     * (какие клавиши зажаты), deltaTime — секунды с прошлого кадра.
     */
    public void update(float deltaTime, float turn, float forward, float strafe, float vertical) {
        // Поворот: угловая скорость × время, поэтому не зависит от FPS.
        rotate(turn, deltaTime);

        // Перемещение: скорость × время. W/S — вдоль взгляда (с учётом pitch),
        // A/D — вбок по горизонтали, Space/Shift — строго по мировой оси Y.
        moveDelta.set(lookDirection).mul(forward)
                .fma(strafe, rightDirection)
                .fma(vertical, up)
                .mul(MOVE_SPEED * deltaTime);

        if (mode == Mode.ORBIT)
            target.add(moveDelta);   // камера летит вместе с точкой облёта
        else
            position.add(moveDelta);

        updateViewMatrix();
    }

    // Поворот вокруг вертикальной оси. Вынесен отдельно: в режиме от первого
    // лица поворот делает физика игрока, а перемещение — она же.
    public void rotate(float turn, float deltaTime) {
        yaw += turn * TURN_SPEED * deltaTime;
        updateViewMatrix();
    }

    // Прямая установка позиции: так камера управляется физикой игрока.
    // Работает только в режиме полёта — в облёте позиция вычисляется из цели.
    public void setPosition(float x, float y, float z) {
        if (mode != Mode.FIRST_PERSON) {
            return;
        }
        position.set(x, y, z);
        updateViewMatrix();
    }

    public Matrix4fc viewMatrix() {
        return viewMatrix;
    }

    // Плоскости проекции нужны шейдеру ASCII, чтобы перевести глубину в метры.
    public float nearPlane() {
        return NEAR_PLANE;
    }

    public float farPlane() {
        return FAR_PLANE;
    }

    public Matrix4fc projectionMatrix() {
        return projectionMatrix;
    }

    private void updateViewMatrix() {
        updateDirections();

        if (mode == Mode.ORBIT) {
            // Сферические координаты вокруг target: yaw — азимут, pitch — высота над горизонтом.
            position.set(
                    target.x + distance * (float) (Math.cos(pitch) * Math.sin(yaw)),
                    target.y + distance * (float) Math.sin(pitch),
                    target.z + distance * (float) (Math.cos(pitch) * Math.cos(yaw))
            );
            viewTarget.set(target);
        } else {
            // В свободном полёте смотрим из position вдоль lookDirection.
            viewTarget.set(position).add(lookDirection);
        }

        // lookAt строит view-матрицу: переносит мир в систему координат камеры.
        viewMatrix.identity().lookAt(position, viewTarget, up);
    }

    private void updateDirections() {
        // yaw — поворот вокруг Y; pitch в ORBIT поднимает камеру, а в FIRST_PERSON
        // опускает взгляд. Формула одна, поэтому при переключении вид не прыгает.
        float cosPitch = (float) Math.cos(pitch);
        float sinPitch = (float) Math.sin(pitch);
        float sinYaw = (float) Math.sin(yaw);
        float cosYaw = (float) Math.cos(yaw);

        lookDirection.set(-sinYaw * cosPitch, -sinPitch, -cosYaw * cosPitch);
        // «Вправо» — горизонтальное направление, перпендикулярное взгляду.
        rightDirection.set(cosYaw, 0.0f, -sinYaw);
    }

    private void updateProjectionMatrix() {
        // perspective: дальние объекты меньше; aspect = ширина/высота не даёт
        // картинке растягиваться при изменении размеров окна.
        projectionMatrix.identity().perspective(fieldOfView, aspect, NEAR_PLANE, FAR_PLANE);
    }
}
