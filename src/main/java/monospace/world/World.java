package monospace.world;

import monospace.app.BlockInteraction;
import monospace.app.PlayerController;
import monospace.app.WorldChunks;
import monospace.camera.Camera;
import monospace.camera.PlayerPose;
import monospace.config.EngineConfig;
import monospace.gfx.Material;
import monospace.scene.Scene;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockType;
import monospace.world.chunk.ChunkManager;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldGenerators;
import monospace.world.generation.WorldStructure;
import monospace.world.generation.feature.PortalFeature;
import monospace.world.generation.feature.WorldFeatures;
import monospace.world.structure.AutoStructurePlacer;
import monospace.world.structure.StructureCatalog;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Один игровой мир. Хранит конфигурацию, состояние и (пока мир активен)
 * чанки, сцену и взаимодействие с блоками.
 *
 * При выгрузке освобождаются меши и объекты сцены, но ChunkManager остаётся:
 * в нём лежат правки игрока, поэтому мир можно сгенерировать заново
 * в том же состоянии.
 */
public final class World {

    private final WorldConfig config;
    private final WorldState state;
    private final EngineConfig engineConfig;
    private final Map<BlockType, Material> materials;
    private final PlayerController player;

    private final WorldGenerator generator;
    private final ChunkManager chunks;
    private final Map<BlockPos, WorldPortal> portals = new LinkedHashMap<>();

    private Scene scene;
    private WorldChunks worldChunks;
    private BlockInteraction interaction;

    public World(WorldConfig config, WorldState state, EngineConfig engineConfig,
                 Map<BlockType, Material> materials, PlayerController player) {
        this.config = config;
        this.state = state;
        this.engineConfig = engineConfig;
        this.materials = materials;
        this.player = player;
        this.generator = WorldGenerators.create(config);

        // Сначала разрешаем порталы в конкретные блоки: их позиции нужны
        // и фиче, которая ставит блоки, и менеджеру переходов.
        for (PortalSpec spec : config.portals()) {
            int surface = generator.surfaceHeight(spec.x(), spec.z());
            int blockY = spec.y() != null ? spec.y()
                    : (surface != WorldGenerator.NO_SURFACE ? surface + 1 : 0);
            BlockPos block = new BlockPos(spec.x(), blockY, spec.z());
            WorldPortal portal = new WorldPortal(spec.id(), block,
                    spec.targetWorld(), spec.targetPortal(), spec.targetSpawn(),
                    spec.targetYaw(), spec.targetPitch(), spec.restoreLastPosition());
            portals.put(block, portal);
        }

        // Пользовательские шаблоны читаются из structures/. Если каталога нет,
        // список пуст и мир генерируется как раньше.
        StructureCatalog structures = StructureCatalog.load(Path.of("structures"));
        List<WorldStructure> features = WorldFeatures.create(config, generator, structures);
        features.addAll(AutoStructurePlacer.create(config, generator, structures));
        // Портал ставится последним, чтобы расчистить место от деревьев.
        features.add(new PortalFeature(new ArrayList<>(portals.values())));

        ChunkSettings chunk = config.chunk();
        // Не генерируем весь радиус за один кадр: иначе переход или первый
        // кадр нового мира надолго замораживает игру.
        this.chunks = new ChunkManager(generator, features,
                chunk.sizeXZ(), chunk.sizeY(), chunk.radiusXZ(), chunk.radiusY(), 1);
    }

    public WorldConfig config() {
        return config;
    }

    public WorldState state() {
        return state;
    }

    public WorldGenerator generator() {
        return generator;
    }

    public ChunkManager chunks() {
        return chunks;
    }

    public Scene scene() {
        return scene;
    }

    public WorldChunks worldChunks() {
        return worldChunks;
    }

    public BlockInteraction interaction() {
        return interaction;
    }

    public WorldEnvironment environment() {
        return config.environment();
    }

    public Map<BlockPos, WorldPortal> portals() {
        return portals;
    }

    public WorldPortal portalAt(BlockPos pos) {
        return portals.get(pos);
    }

    public WorldPortal portal(String id) {
        for (WorldPortal portal : portals.values()) {
            if (portal.id().equals(id)) {
                return portal;
            }
        }
        return null;
    }

    public PlayerPose initialPose() {
        return poseAt(config.spawn());
    }

    // Переводит описание точки в конкретную позу. Если высота не задана,
    // берётся поверхность генератора; для миров без поверхности — y из конфига.
    public PlayerPose poseAt(SpawnSpec spawn) {
        int surface = generator.surfaceHeight(spawn.x(), spawn.z());
        int feetY = spawn.y() != null ? spawn.y()
                : (surface != WorldGenerator.NO_SURFACE ? surface + 1 : 0);
        return new PlayerPose(spawn.x() + 0.5f, feetY + PlayerController.EYE_HEIGHT,
                spawn.z() + 0.5f, spawn.yaw(), spawn.pitch());
    }

    public void load(PlayerPose pose) {
        if (scene != null) {
            return;
        }

        ChunkSettings chunk = config.chunk();
        int targetChunks = (chunk.radiusXZ() * 2 + 1)
                * (chunk.radiusXZ() * 2 + 1)
                * (chunk.radiusY() * 2 + 1);
        System.out.println("World " + config.id() + ": chunk "
                + chunk.sizeXZ() + "x" + chunk.sizeY() + "x" + chunk.sizeXZ()
                + ", radius " + chunk.radiusXZ() + "/" + chunk.radiusY()
                + " (" + targetChunks + " chunks)");

        scene = new Scene();
        WorldEnvironment env = environment();
        scene.setAmbient(env.lighting().ambientR(), env.lighting().ambientG(),
                env.lighting().ambientB());
        scene.sun().direction.set(env.lighting().sunDirX(), env.lighting().sunDirY(),
                env.lighting().sunDirZ());
        scene.sun().color.set(env.lighting().sunR(), env.lighting().sunG(),
                env.lighting().sunB());
        scene.sun().intensity = env.lighting().sunIntensity();

        worldChunks = new WorldChunks(chunks, scene, materials,
                chunk.fadeIn(), chunk.fadeFrom());
        interaction = new BlockInteraction(chunks, scene, engineConfig, player,
                materials, portals);

        chunks.update(pose.x(), pose.y(), pose.z());
        worldChunks.update(pose.x(), pose.y(), pose.z(), 0.0f);
    }

    public void unload() {
        if (scene == null) {
            return;
        }
        worldChunks.unloadAll();
        interaction.clearEffects();
        chunks.clearLoaded();
        worldChunks = null;
        interaction = null;
        scene = null;
    }

    // Обновление активного мира: подгрузка/выгрузка чанков и проявление.
    public void update(Camera camera, float deltaTime) {
        if (worldChunks != null) {
            worldChunks.update(camera.position().x, camera.position().y,
                    camera.position().z, deltaTime);
        }
    }
}
