package monospace.app;

import monospace.camera.Camera;
import monospace.config.EngineConfig;
import monospace.gfx.BlockMaterials;
import monospace.gfx.Material;
import monospace.gfx.Mesh;
import monospace.gfx.MeshData;
import monospace.scene.GameObject;
import monospace.scene.Scene;
import monospace.world.BlockType;
import monospace.world.chunk.BlockHit;
import monospace.world.chunk.BlockRaycaster;
import monospace.world.chunk.ChunkManager;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * Взаимодействие с блоками: установка по правой кнопке, разрушение по левой.
 *
 * Луч пускается из камеры по направлению взгляда, поэтому прицел — центр экрана.
 * Разрушение срабатывает не мгновенно, а после удержания кнопки в течение
 * заданной задержки; если отпустить кнопку или отвести взгляд, прогресс сбрасывается.
 *
 * Анимация сделана «призраком» блока: отдельный объект-куб, который меняет
 * масштаб и исчезает. Сама геометрия мира при этом не анимируется — чанк просто
 * перестраивается один раз.
 */
public final class BlockInteraction {

    // Сколько времени живёт анимация установки и разрушения.
    private static final float PLACE_START_SCALE = 1.35f;
    private static final float BREAK_END_SCALE = 0.1f;

    private final ChunkManager manager;
    private final Scene scene;
    private final EngineConfig config;
    private final PlayerController player;

    // Материал на тип блока общий: цвет берётся из BlockType.
    private final Map<BlockType, Material> materials = new LinkedHashMap<>();
    private final List<Effect> effects = new ArrayList<>();

    private BlockHit target;
    private float breakProgress;
    private boolean previousPlaceHeld;
    // Блок, на котором сейчас копится прогресс разрушения.
    private BlockHit breakingBlock;

    public BlockInteraction(ChunkManager manager, Scene scene, EngineConfig config,
                            PlayerController player) {
        this.manager = manager;
        this.scene = scene;
        this.config = config;
        this.player = player;

        for (BlockType type : BlockType.values()) {
            if (type.solid()) {
                materials.put(type, BlockMaterials.create(type));
            }
        }
    }

    // Блок, на который сейчас смотрит камера (может быть null).
    public BlockHit target() {
        return target;
    }

    public void update(Camera camera, float deltaTime, boolean breakHeld, boolean placeHeld) {
        updateTarget(camera);
        updateBreaking(deltaTime, breakHeld);
        updatePlacing(camera, placeHeld);
        updateEffects(deltaTime);
    }

    private void updateTarget(Camera camera) {
        target = BlockRaycaster.cast(
                camera.position().x, camera.position().y, camera.position().z,
                camera.lookDirection().x, camera.lookDirection().y, camera.lookDirection().z,
                config.interactionReach, manager);
    }

    private void updateBreaking(float deltaTime, boolean held) {
        if (!held || target == null) {
            breakProgress = 0.0f;
            breakingBlock = null;
            return;
        }

        // Если прицел перешёл на другой блок, прогресс начинается заново:
        // иначе можно «накопить» удержание на одном блоке и сломать соседний.
        if (breakingBlock == null
                || breakingBlock.x() != target.x()
                || breakingBlock.y() != target.y()
                || breakingBlock.z() != target.z()) {
            breakProgress = 0.0f;
            breakingBlock = target;
        }

        breakProgress += deltaTime;
        if (breakProgress < config.interactionBreakDelay) {
            return;
        }

        // Задержка вышла — блок исчезает, а на его месте проигрывается анимация.
        breakProgress = 0.0f;
        breakingBlock = null;
        BlockType type = manager.blockAt(target.x(), target.y(), target.z());
        if (manager.setBlock(target.x(), target.y(), target.z(), BlockType.AIR)) {
            spawnEffect(target.x(), target.y(), target.z(), type, false);
        }
    }

    private void updatePlacing(Camera camera, boolean held) {
        // Установка срабатывает по нажатию, а не по удержанию.
        boolean pressed = held && !previousPlaceHeld;
        previousPlaceHeld = held;
        if (!pressed || target == null) {
            return;
        }

        int x = target.neighbourX();
        int y = target.neighbourY();
        int z = target.neighbourZ();
        if (manager.blockAt(x, y, z) != BlockType.AIR) {
            return;
        }
        // Нельзя ставить блок внутрь себя: иначе игрок застревает в стене.
        if (player.overlapsBlock(camera, x, y, z)) {
            return;
        }

        BlockType type = BlockType.STONE;
        if (manager.setBlock(x, y, z, type)) {
            spawnEffect(x, y, z, type, true);
        }
    }

    private void spawnEffect(int x, int y, int z, BlockType type, boolean placing) {
        GameObject object = new GameObject(placing ? "place_effect" : "break_effect");
        object.setMesh(new Mesh(cubeMeshData()));
        object.setMaterial(materials.get(type));
        object.transform().setPosition(x + 0.5f, y + 0.5f, z + 0.5f);
        object.transform().setScale(placing ? PLACE_START_SCALE : 1.0f,
                placing ? PLACE_START_SCALE : 1.0f,
                placing ? PLACE_START_SCALE : 1.0f);
        // Призрак не должен становиться источником света.
        object.setEmitsLight(false);
        scene.add(object);

        effects.add(new Effect(object, config.interactionAnimationSeconds, placing));
    }

    private void updateEffects(float deltaTime) {
        Iterator<Effect> iterator = effects.iterator();
        while (iterator.hasNext()) {
            Effect effect = iterator.next();
            effect.age += deltaTime;

            float progress = Math.min(effect.age / effect.duration, 1.0f);
            // Установка: куб уменьшается до размера блока.
            // Разрушение: куб сжимается и исчезает.
            float scale = effect.placing
                    ? PLACE_START_SCALE + (1.0f - PLACE_START_SCALE) * progress
                    : 1.0f + (BREAK_END_SCALE - 1.0f) * progress;
            effect.object.transform().setScale(scale, scale, scale);

            if (progress >= 1.0f) {
                scene.remove(effect.object);
                effect.object.mesh().destroy();
                iterator.remove();
            }
        }
    }

    // Призрак блока: куб 1x1x1, центр которого совпадает с центром блока.
    private static MeshData cubeMeshData() {
        float[] positions = {
                // передняя грань
                -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
                // задняя
                -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f,
                // левая
                -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f,
                // правая
                0.5f, -0.5f, 0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f,
                // нижняя
                -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f,
                // верхняя
                -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f
        };
        float[] uvs = {
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1
        };
        int[] indices = {
                0, 1, 2, 0, 2, 3,
                4, 5, 6, 4, 6, 7,
                8, 9, 10, 8, 10, 11,
                12, 13, 14, 12, 14, 15,
                16, 17, 18, 16, 18, 19,
                20, 21, 22, 20, 22, 23
        };
        return new MeshData(positions, uvs, indices);
    }

    // Одна анимация: объект-призрак и время его жизни.
    private static final class Effect {
        private final GameObject object;
        private final float duration;
        private final boolean placing;
        private float age;

        private Effect(GameObject object, float duration, boolean placing) {
            this.object = object;
            this.duration = duration;
            this.placing = placing;
        }
    }
}
