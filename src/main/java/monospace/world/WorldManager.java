package monospace.world;

import monospace.app.PlayerController;
import monospace.camera.Camera;
import monospace.camera.PlayerPose;
import monospace.world.block.BlockPos;
import monospace.config.EngineConfig;
import monospace.gfx.Material;
import monospace.world.block.BlockType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Управление мирами: старт, переходы, выгрузка неактивных миров.
 *
 * Активен всегда ровно один мир. Перед переходом сохраняется поза игрока,
 * текущий мир выгружается, целевой загружается заново по своему seed.
 * Так количество миров не влияет на память.
 */
public final class WorldManager {

    public interface Listener {
        void onWorldChanged(World world, PlayerPose pose);
    }

    private final WorldCatalog catalog;
    private final Map<String, World> worlds = new LinkedHashMap<>();
    private final Listener listener;
    private World active;

    public WorldManager(EngineConfig config, WorldCatalog catalog,
                        Map<BlockType, Material> materials,
                        PlayerController player, Listener listener) {
        this.catalog = catalog;
        this.listener = listener;
        for (WorldConfig worldConfig : catalog.worlds().values()) {
            worlds.put(worldConfig.id(), new World(worldConfig,
                    new WorldState(worldConfig.id()), config, materials, player));
        }
    }

    public void start() {
        World world = worlds.get(catalog.startWorld());
        if (world == null) {
            throw new IllegalStateException("Start world not found: " + catalog.startWorld());
        }
        PlayerPose pose = world.initialPose();
        world.load(pose);
        active = world;
        world.state().markVisited();
        listener.onWorldChanged(world, pose);
        System.out.println("World started: " + world.config().id());
    }

    public World active() {
        return active;
    }

    public void update(Camera camera, float deltaTime) {
        if (active != null) {
            active.update(camera, deltaTime);
        }
    }

    /**
     * Выполняет переход. Вызывается после того, как игрок использовал портал;
     * текущая поза — позиция глаз игрока до перехода.
     */
    public void usePortal(WorldPortal portal, PlayerPose currentPose) {
        if (active == null) {
            return;
        }
        World target = worlds.get(portal.targetWorld());
        if (target == null) {
            System.err.println("Portal target world not found: " + portal.targetWorld());
            return;
        }

        active.state().setLastPose(currentPose);

        PlayerPose targetPose;
        if (portal.restoreLastPosition() && target.state().lastPose() != null) {
            targetPose = target.state().lastPose();
        } else if (portal.targetSpawn() != null) {
            // Явная точка входа из конфигурации важнее положения портала.
            targetPose = target.poseAt(portal.targetSpawn());
        } else {
            WorldPortal targetPortal = target.portal(portal.targetPortal());
            if (targetPortal != null) {
                BlockPos block = targetPortal.block();
                targetPose = new PlayerPose(block.x() + 0.5f,
                        block.y() + 1.0f + PlayerController.EYE_HEIGHT,
                        block.z() + 0.5f,
                        portal.targetYaw(), portal.targetPitch());
            } else {
                targetPose = target.initialPose();
            }
        }

        World previous = active;
        if (target != previous) {
            // Сначала загружаем цель: если загрузка не удастся, текущий мир
            // останется целым.
            target.load(targetPose);
            previous.unload();
            active = target;
        }
        target.state().markVisited();
        listener.onWorldChanged(target, targetPose);
        System.out.println("World transition: " + previous.config().id()
                + " -> " + target.config().id()
                + " at " + String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f",
                targetPose.x(), targetPose.y(), targetPose.z()));
    }

    public void dispose() {
        for (World world : worlds.values()) {
            world.unload();
        }
        active = null;
    }
}
