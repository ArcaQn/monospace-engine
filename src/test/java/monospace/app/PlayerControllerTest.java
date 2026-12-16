package monospace.app;

import monospace.camera.Camera;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkManager;
import monospace.world.generation.WorldGenerator;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки игрока: гравитация по умолчанию включена, F6 её переключает,
 * а коллизии работают независимо от переключателя.
 */
class PlayerControllerTest {

    private static final int SIZE_XZ = 16;
    private static final int SIZE_Y = 256;
    private static final float STEP = 1.0f / 60.0f;
    private static final float EYE_HEIGHT = 1.62f;

    // Плоский тестовый мир: проверяется физика игрока, а не генерация.
    private static final WorldGenerator TEST_WORLD = new WorldGenerator() {
        @Override
        public void generate(Chunk chunk) {
            for (int x = 0; x < chunk.sizeXZ(); x++) {
                for (int z = 0; z < chunk.sizeXZ(); z++) {
                    chunk.set(x, -chunk.worldMinY(), z, BlockType.STONE);
                }
            }
        }

        @Override
        public BlockType blockAt(int x, int y, int z) {
            return y <= 0 ? BlockType.STONE : BlockType.AIR;
        }

        @Override
        public int surfaceHeight(int x, int z) {
            return 0;
        }
    };

    private static ChunkManager world() {
        ChunkManager manager = new ChunkManager(TEST_WORLD, SIZE_XZ, SIZE_Y, 1, 1);
        manager.update(0, 0, 0);
        return manager;
    }

    private static Camera camera(ChunkManager world) {
        Camera camera = new Camera(true);
        camera.setPosition(0.5f, groundTop(world) + EYE_HEIGHT, 0.5f);
        return camera;
    }

    private static float groundTop(ChunkManager world) {
        return world.generator().surfaceHeight(0, 0) + 1.0f;
    }

    @Test
    void gravityIsEnabledByDefault() {
        PlayerController player = new PlayerController(world());
        assertTrue(player.gravityEnabled());
    }

    @Test
    void toggleSwitchesGravityBothWays() {
        PlayerController player = new PlayerController(world());

        player.toggleGravity();
        assertFalse(player.gravityEnabled());

        player.toggleGravity();
        assertTrue(player.gravityEnabled());
    }

    @Test
    void playerFallsAndLandsOnGround() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);

        // Даём упасть: двух секунд при 60 кадрах достаточно.
        for (int i = 0; i < 120; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }

        float expectedEyeY = groundTop(world) + EYE_HEIGHT;
        assertEquals(expectedEyeY, camera.position().y, 0.05f);

        // На земле игрок остаётся на месте: гравитация больше не тянет вниз.
        float before = camera.position().y;
        player.update(camera, STEP, 0, 0, 0, 0);
        assertEquals(before, camera.position().y, 0.01f);
    }

    @Test
    void playerDoesNotSinkWithoutGravity() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);
        player.toggleGravity();

        float startY = camera.position().y;
        player.update(camera, STEP, 0, 0, 0, 0);
        // Без гравитации и без ввода игрок висит на месте.
        assertEquals(startY, camera.position().y, 1.0e-4f);
    }

    @Test
    void playerJumpsAndReturnsToGround() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);

        // Сначала приземляемся.
        for (int i = 0; i < 120; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }
        float groundEyeY = camera.position().y;

        // Одно нажатие прыжка.
        player.update(camera, STEP, 0, 0, 0, 1.0f);

        float maxY = camera.position().y;
        for (int i = 0; i < 120; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
            maxY = Math.max(maxY, camera.position().y);
        }

        // Высота прыжка при v = 8 и g = 24 — примерно 1.3 блока.
        assertTrue(maxY - groundEyeY > 0.9f, "jump is too low: " + (maxY - groundEyeY));
        assertTrue(maxY - groundEyeY < 1.6f, "jump is too high: " + (maxY - groundEyeY));
        assertEquals(groundEyeY, camera.position().y, 0.05f);
    }

    @Test
    void collisionsStayActiveWithoutGravity() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);
        player.toggleGravity();

        // Опускаемся вниз при выключенной гравитации: блоки должны остановить игрока.
        for (int i = 0; i < 200; i++) {
            player.update(camera, STEP, 0, 0, 0, -1.0f);
        }

        assertEquals(groundTop(world) + EYE_HEIGHT, camera.position().y, 0.05f);
    }

    @Test
    void blockInsidePlayerIsDetected() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);

        // Приземляемся, чтобы позиция была предсказуемой.
        for (int i = 0; i < 120; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }

        int blockX = (int) Math.floor(camera.position().x);
        int blockZ = (int) Math.floor(camera.position().z);
        int feetBlockY = (int) Math.floor(camera.position().y - EYE_HEIGHT);
        int headBlockY = feetBlockY + 1;

        // Блок в ногах и на уровне головы пересекается с телом — ставить нельзя.
        assertTrue(player.overlapsBlock(camera, blockX, feetBlockY, blockZ));
        assertTrue(player.overlapsBlock(camera, blockX, headBlockY, blockZ));

        // Блок на два блока выше — уже не мешает.
        assertFalse(player.overlapsBlock(camera, blockX, headBlockY + 2, blockZ));
        // И на два блока в стороне — тоже.
        assertFalse(player.overlapsBlock(camera, blockX + 2, feetBlockY, blockZ));
    }

    @Test
    void cannotJumpInMidair() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);

        // Приземляемся, чтобы флаг «на земле» был выставлен.
        for (int i = 0; i < 120; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }

        // Оказываемся в воздухе и ждём дольше coyote time (0.1 с).
        camera.setPosition(camera.position().x, camera.position().y + 5.0f, camera.position().z);
        for (int i = 0; i < 10; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }
        float beforeJump = camera.position().y;

        // Попытка прыжка не должна подбросить: окно уже истекло.
        player.update(camera, STEP, 0, 0, 0, 1.0f);
        player.update(camera, STEP, 0, 0, 0, 0);

        assertTrue(camera.position().y < beforeJump, "jump in midair must not lift the player");
    }

    @Test
    void jumpWorksRightAfterLeavingGround() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);

        float groundTop = groundTop(world);
        camera.setPosition(0.5f, groundTop + 5.0f, 0.5f);
        for (int i = 0; i < 120; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }

        // Убираем опору и прыгаем сразу: это ещё внутри окна coyote time.
        int blockY = (int) Math.floor(groundTop) - 1;
        assertTrue(world.setBlock(0, blockY, 0, BlockType.AIR));

        float beforeJump = camera.position().y;
        player.update(camera, STEP, 0, 0, 0, 1.0f);

        assertTrue(camera.position().y > beforeJump,
                "coyote time must allow a jump right after leaving the ground");
    }

    @Test
    void cannotJumpAfterWalkingOffLedge() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);

        // Ставим игрока в центр колонки и даём приземлиться: так он опирается
        // ровно на один блок, и его можно убрать.
        float groundTop = groundTop(world);
        camera.setPosition(0.5f, groundTop + 5.0f, 0.5f);
        for (int i = 0; i < 120; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }
        assertEquals(groundTop + EYE_HEIGHT, camera.position().y, 0.05f);

        // Убираем блок под ногами — игрок начинает падать.
        int blockY = (int) Math.floor(groundTop) - 1;
        assertTrue(world.setBlock(0, blockY, 0, BlockType.AIR),
                "block under the player must be removed");

        float yBeforeFall = camera.position().y;
        for (int i = 0; i < 10; i++) {
            player.update(camera, STEP, 0, 0, 0, 0);
        }
        assertTrue(camera.position().y < yBeforeFall, "player must start falling");
        float yBeforeJump = camera.position().y;

        // Нажатие прыжка в падении не подбрасывает.
        player.update(camera, STEP, 0, 0, 0, 1.0f);
        player.update(camera, STEP, 0, 0, 0, 0);

        assertTrue(camera.position().y < yBeforeJump, "jump after leaving the ledge must not lift the player");
    }

    @Test
    void fastFallDoesNotTunnelThroughGround() {
        ChunkManager world = world();
        PlayerController player = new PlayerController(world);
        Camera camera = camera(world);

        // Ставим игрока высоко и роняем крупным шагом времени: за один кадр
        // он пролетает много блоков, и раньше это приводило к проваливанию.
        float groundEyeY = groundTop(world) + EYE_HEIGHT;
        camera.setPosition(0.5f, groundEyeY + 60.0f, 0.5f);

        for (int i = 0; i < 300; i++) {
            player.update(camera, 0.1f, 0, 0, 0, 0);
            assertTrue(camera.position().y >= groundEyeY - 0.05f,
                    "player fell through the ground at frame " + i);
        }

        assertEquals(groundEyeY, camera.position().y, 0.05f);
    }
}
