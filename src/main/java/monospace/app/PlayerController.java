package monospace.app;

import monospace.camera.Camera;
import monospace.world.chunk.ChunkManager;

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
    private static final float EYE_HEIGHT = 1.62f;
    private static final float BODY_HEIGHT = 1.8f;
    private static final float HALF_WIDTH = 0.3f;

    private static final float MOVE_SPEED = 5.5f;
    // Ускорение свободного падения и предел скорости падения.
    private static final float GRAVITY = 24.0f;
    private static final float MAX_FALL_SPEED = 50.0f;

    private final ChunkManager world;

    private boolean gravityEnabled = true;
    private float velocityY;

    public PlayerController(ChunkManager world) {
        this.world = world;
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
        System.out.println("Gravity: " + (gravityEnabled ? "on" : "off"));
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

        float deltaY;
        if (gravityEnabled) {
            velocityY = Math.max(-MAX_FALL_SPEED, velocityY - GRAVITY * deltaTime);
            deltaY = velocityY * deltaTime;
            // При включённой гравитации подъём и спуск с клавиш не работают.
            vertical = 0.0f;
        } else {
            velocityY = 0.0f;
            deltaY = vertical * MOVE_SPEED * deltaTime;
        }

        // Движение по осям отдельно: если по одной оси упёрлись в блок,
        // движение по остальным продолжается — получается скольжение вдоль стены.
        if (isFree(feetX + deltaX, feetY, feetZ)) {
            feetX += deltaX;
        }
        if (isFree(feetX, feetY, feetZ + deltaZ)) {
            feetZ += deltaZ;
        }
        if (isFree(feetX, feetY + deltaY, feetZ)) {
            feetY += deltaY;
        } else if (deltaY < 0.0f) {
            // Приземление: ставим ноги на верхнюю грань блока, который помешал.
            feetY = (float) Math.floor(feetY + deltaY) + 1.0f;
            velocityY = 0.0f;
        } else {
            // Удар головой о потолок.
            velocityY = 0.0f;
        }

        camera.setPosition(feetX, feetY + EYE_HEIGHT, feetZ);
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
                    if (world.blockAt(x, y, z).solid()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
