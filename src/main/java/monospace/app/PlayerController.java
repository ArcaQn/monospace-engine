package monospace.app;

import monospace.camera.Camera;
import monospace.world.block.BlockAccess;

import org.joml.Vector3f;

/**
 * Управление игроком в режиме от первого лица: движение, гравитация и коллизии.
 *
 * Камера — это «глаза» игрока, поэтому позиция камеры считается от ног:
 * ноги + EYE_HEIGHT = точка обзора. Так проще проверять столкновения: тело
 * описывается коробкой от ног до макушки.
 *
 * Гравитация только тянет вниз. Коллизии работают всегда: и при включённой,
 * и при выключенной гравитации игрок не проходит сквозь блоки.
 */
public final class PlayerController {

    // Размеры тела игрока в блоках.
    public static final float EYE_HEIGHT = 1.62f;
    private static final float BODY_HEIGHT = 1.8f;
    private static final float HALF_WIDTH = 0.3f;

    private static final float MOVE_SPEED = 5.5f;
    // Ускорение свободного падения и предел скорости падения.
    private static final float GRAVITY = 24.0f;
    private static final float MAX_FALL_SPEED = 50.0f;
    // Начальная скорость прыжка: высота = v^2 / (2g) ≈ 1.3 блока при g = 24.
    private static final float JUMP_SPEED = 8.0f;
    // Окно после схода с края, в котором прыжок ещё разрешён (coyote time).
    private static final float COYOTE_TIME = 0.1f;
    // Дробление шага при перемещении: за один подшаг игрок не должен перескочить блок.
    private static final float MAX_SUBSTEP = 0.4f;

    private BlockAccess world;

    private boolean gravityEnabled = true;
    private float velocityY;
    private boolean previousJumpHeld;
    // Сколько времени прошло с тех пор, как под ногами пропала опора.
    private float timeSinceGrounded;

    public PlayerController(BlockAccess world) {
        this.world = world;
    }

    // При переходе между мирами игрок остаётся тем же, но коллизии
    // начинают считаться по блокам другого мира.
    public void setWorld(BlockAccess world) {
        this.world = world;
        resetMotion();
    }

    // Сбрасывает накопленную скорость, чтобы после телепорта игрок не «долетел»
    // по инерции из предыдущего мира.
    public void resetMotion() {
        velocityY = 0.0f;
        previousJumpHeld = false;
        timeSinceGrounded = COYOTE_TIME + 1.0f;
    }

    public boolean gravityEnabled() {
        return gravityEnabled;
    }

    // F6: выключение и включение гравитации. Столкновения при этом не меняются.
    public void toggleGravity() {
        gravityEnabled = !gravityEnabled;
        if (gravityEnabled) {
            velocityY = 0.0f;
        }
    }

    /**
     * @param turn     поворот влево/вправо (-1..1)
     * @param forwardInput движение вперёд/назад (-1..1)
     * @param strafe   движение вбок (-1..1)
     * @param vertical подъём/спуск, работает только при выключенной гравитации
     */
    public void update(Camera camera, float deltaTime, float turn, float forwardInput,
                       float strafe, float vertical) {
        if (camera.mode() == Camera.Mode.ORBIT) {
            // В режиме облёта физики нет: камера летает как раньше.
            camera.update(deltaTime, turn, forwardInput, strafe, vertical);
            return;
        }

        camera.rotate(turn, deltaTime);

        // Горизонтальное направление взгляда: наклон вверх-вниз не должен
        // разгонять игрока по вертикали.
        Vector3f look = camera.lookDirection();
        float lookX = look.x;
        float lookZ = look.z;
        float length = (float) Math.sqrt(lookX * lookX + lookZ * lookZ);
        if (length < 1.0e-4f) {
            lookX = 0.0f;
            lookZ = -1.0f;
        } else {
            lookX /= length;
            lookZ /= length;
        }
        // «Вправо» — перпендикуляр к направлению взгляда в горизонтальной плоскости.
        float rightX = -lookZ;
        float rightZ = lookX;

        float step = MOVE_SPEED * deltaTime;
        float deltaX = (lookX * forwardInput + rightX * strafe) * step;
        float deltaZ = (lookZ * forwardInput + rightZ * strafe) * step;

        Vector3f position = camera.position();
        float feetX = position.x;
        float feetY = position.y - EYE_HEIGHT;
        float feetZ = position.z;

        float deltaY = verticalDelta(deltaTime, vertical, feetX, feetY, feetZ);

        // Движение по осям отдельно: упёрлись в блок по одной оси — по остальным
        // движение продолжается, получается скольжение вдоль стены.
        feetX = moveHorizontal(feetX, feetY, feetZ, deltaX, true);
        feetZ = moveHorizontal(feetX, feetY, feetZ, deltaZ, false);
        feetY = moveVertical(feetX, feetY, feetZ, deltaY);

        camera.setPosition(feetX, feetY + EYE_HEIGHT, feetZ);
    }

    // Вертикальный шаг за кадр: гравитация, прыжок или свободный подъём.
    private float verticalDelta(float deltaTime, float vertical, float feetX, float feetY, float feetZ) {
        boolean jumpHeld = vertical > 0.0f;
        float deltaY;

        if (gravityEnabled) {
            // Опора проверяется каждый кадр. Небольшое окно после схода с края
            // (coyote time) позволяет прыгнуть, если блок только что пропал
            // из-под ног — так прыжок не «съедается» на границе блоков.
            boolean supported = isSupported(feetX, feetY, feetZ);
            timeSinceGrounded = supported ? 0.0f : timeSinceGrounded + deltaTime;

            if (jumpHeld && !previousJumpHeld && timeSinceGrounded <= COYOTE_TIME) {
                velocityY = JUMP_SPEED;
                // Сразу выводим из окна, иначе удержание клавиши дало бы второй прыжок.
                timeSinceGrounded = COYOTE_TIME + 1.0f;
            }
            velocityY = Math.max(-MAX_FALL_SPEED, velocityY - GRAVITY * deltaTime);
            deltaY = velocityY * deltaTime;
        } else {
            velocityY = 0.0f;
            timeSinceGrounded = COYOTE_TIME + 1.0f;
            deltaY = vertical * MOVE_SPEED * deltaTime;
        }

        previousJumpHeld = jumpHeld;
        return deltaY;
    }

    // Двигает по X или Z, дробя шаг: иначе на большой скорости игрок проскочит блок.
    private float moveHorizontal(float feetX, float feetY, float feetZ, float delta, boolean alongX) {
        float remaining = delta;
        while (Math.abs(remaining) > 1.0e-6f) {
            float step = Math.max(-MAX_SUBSTEP, Math.min(MAX_SUBSTEP, remaining));
            float nextX = alongX ? feetX + step : feetX;
            float nextZ = alongX ? feetZ : feetZ + step;
            if (!isFree(nextX, feetY, nextZ)) {
                break;
            }
            feetX = nextX;
            feetZ = nextZ;
            remaining -= step;
        }
        return alongX ? feetX : feetZ;
    }

    // Стоит ли игрок на блоке: проверяем тонкий слой прямо под ногами.
    private boolean isSupported(float feetX, float feetY, float feetZ) {
        return !isFree(feetX, feetY - 0.05f, feetZ);
    }

    // Двигает по Y. При столкновении сверху ставит ноги на грань блока,
    // снизу — гасит подъём. Дробление шага не даёт провалиться сквозь землю.
    private float moveVertical(float feetX, float feetY, float feetZ, float deltaY) {
        float remaining = deltaY;
        while (Math.abs(remaining) > 1.0e-6f) {
            float step = Math.max(-MAX_SUBSTEP, Math.min(MAX_SUBSTEP, remaining));
            if (isFree(feetX, feetY + step, feetZ)) {
                feetY += step;
                remaining -= step;
                continue;
            }

            if (step < 0.0f) {
                // Приземление: ноги на верхнюю грань блока, который помешал.
                feetY = (float) Math.floor(feetY + step) + 1.0f;
            }
            velocityY = 0.0f;
            break;
        }
        return feetY;
    }

    // Пересекается ли блок с телом игрока. Нужно, чтобы нельзя было поставить
    // блок внутрь себя и застрять.
    public boolean overlapsBlock(Camera camera, int blockX, int blockY, int blockZ) {
        Vector3f position = camera.position();
        float feetX = position.x;
        float feetY = position.y - EYE_HEIGHT;
        float feetZ = position.z;

        return blockX + 1.0f > feetX - HALF_WIDTH
                && blockX < feetX + HALF_WIDTH
                && blockY + 1.0f > feetY
                && blockY < feetY + BODY_HEIGHT
                && blockZ + 1.0f > feetZ - HALF_WIDTH
                && blockZ < feetZ + HALF_WIDTH;
    }

    // Свободна ли коробка игрока в указанной точке (координаты ног).
    private boolean isFree(float feetX, float feetY, float feetZ) {
        float minX = feetX - HALF_WIDTH;
        float maxX = feetX + HALF_WIDTH;
        float minY = feetY;
        float maxY = feetY + BODY_HEIGHT;
        float minZ = feetZ - HALF_WIDTH;
        float maxZ = feetZ + HALF_WIDTH;

        for (int x = (int) Math.floor(minX); x <= (int) Math.floor(maxX); x++) {
            for (int y = (int) Math.floor(minY); y <= (int) Math.floor(maxY); y++) {
                for (int z = (int) Math.floor(minZ); z <= (int) Math.floor(maxZ); z++) {
                    if (world.blockAt(x, y, z).blocking()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
