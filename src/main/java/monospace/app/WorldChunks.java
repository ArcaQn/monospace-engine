package monospace.app;

import monospace.gfx.Material;
import monospace.gfx.Mesh;
import monospace.gfx.MeshData;
import monospace.scene.GameObject;
import monospace.scene.Scene;
import monospace.world.block.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkManager;
import monospace.world.chunk.ChunkMesher;
import monospace.world.chunk.ChunkPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Связывает чанки со сценой: на каждый загруженный чанк создаёт объекты сцены,
 * а при выгрузке удаляет их и освобождает видеопамять.
 *
 * Здесь же лежит единственное место, где чанки встречаются с рендерингом:
 * сами чанки и их сетки ничего не знают про OpenGL.
 */
public final class WorldChunks {

    private final ChunkManager manager;
    private final Scene scene;
    // Длительность проявления чанка и его начальная яркость (0 — без эффекта).
    private final float fadeDuration;
    private final float fadeFrom;

    // Объекты сцены по чанкам: при выгрузке нужно знать, что именно удалять.
    private final Map<ChunkPos, List<GameObject>> objectsByChunk = new HashMap<>();
    // Возраст проявления каждого чанка: пока чанк не «проявился», он затемнён.
    private final Map<ChunkPos, Float> fadeAges = new HashMap<>();
    // Материалы общие для всех чанков и миров: текстуры не дублируются.
    private final Map<BlockType, Material> materials;

    private int lastReportedCount = -1;

    public WorldChunks(ChunkManager manager, Scene scene, Map<BlockType, Material> materials,
                       float fadeDuration, float fadeFrom) {
        this.manager = manager;
        this.scene = scene;
        this.materials = materials;
        this.fadeDuration = fadeDuration;
        this.fadeFrom = fadeFrom;
    }

    public ChunkManager manager() {
        return manager;
    }

    // Вызывается каждый кадр: подгружает и выгружает чанки вокруг камеры.
    public void update(float cameraX, float cameraY, float cameraZ, float deltaTime) {
        manager.update(cameraX, cameraY, cameraZ);

        List<Chunk> loaded = manager.takeLoaded();
        for (Chunk chunk : loaded) {
            addChunkObjects(chunk, true);
        }

        List<Chunk> unloaded = manager.takeUnloaded();
        for (Chunk chunk : unloaded) {
            fadeAges.remove(chunk.pos());
            removeChunkObjects(chunk);
        }

        // Изменённые блоки: пересобираем геометрию только затронутых чанков.
        for (ChunkPos pos : manager.takeDirty()) {
            Chunk chunk = manager.chunkAt(pos);
            if (chunk != null) {
                // Пересборка не должна запускать проявление заново: иначе чанк
                // мигает при каждой установке или разрушении блока.
                removeChunkObjects(chunk);
                addChunkObjects(chunk, false);
            }
        }

        int count = manager.loadedCount();
        if (count != lastReportedCount) {
            lastReportedCount = count;
            System.out.println("Chunks loaded: " + count);
        }

        updateFade(deltaTime);
    }

    // Плавное проявление: яркость чанка растёт от fadeFrom до 1 за fadeDuration.
    private void updateFade(float deltaTime) {
        if (fadeDuration <= 0.0f || fadeAges.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<ChunkPos, Float>> iterator = fadeAges.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<ChunkPos, Float> entry = iterator.next();
            float age = entry.getValue() + deltaTime;
            float tint = ChunkFade.tint(age, fadeDuration, fadeFrom);

            List<GameObject> objects = objectsByChunk.get(entry.getKey());
            if (objects != null) {
                for (GameObject object : objects) {
                    // Чанк проявляется из белой дымки: 1 - tint даёт 0.8 -> 0.
                    object.setWhiten(1.0f - tint);
                }
            }

            if (tint >= 1.0f) {
                iterator.remove();
            } else {
                entry.setValue(age);
            }
        }
    }

    private void addChunkObjects(Chunk chunk, boolean isNew) {
        Map<BlockType, MeshData> meshes = ChunkMesher.build(chunk, manager);
        List<GameObject> objects = new ArrayList<>();
        float tint = ChunkFade.rebuildTint(isNew, fadeAges.get(chunk.pos()), fadeDuration, fadeFrom);

        for (Map.Entry<BlockType, MeshData> entry : meshes.entrySet()) {
            BlockType type = entry.getKey();
            GameObject object = new GameObject("chunk_" + chunk.pos() + "_" + type.name());
            object.setMesh(new Mesh(entry.getValue()));
            object.setMaterial(materials.get(type));
            // Материал блока может светиться, но сам чанк источником света не является:
            // иначе один светящийся блок превратил бы в лампу весь чанк.
            object.setEmitsLight(false);
            object.setWhiten(1.0f - tint);
            scene.add(object);
            objects.add(object);
        }

        objectsByChunk.put(chunk.pos(), objects);
        if (isNew && fadeDuration > 0.0f) {
            fadeAges.put(chunk.pos(), 0.0f);
        }
    }

    // Полная выгрузка мира: убирает все чанки из сцены и освобождает их меши.
    // Правки игрока остаются в ChunkManager и применяются при повторной загрузке.
    public void unloadAll() {
        for (List<GameObject> objects : objectsByChunk.values()) {
            for (GameObject object : objects) {
                scene.remove(object);
                object.mesh().destroy();
            }
        }
        objectsByChunk.clear();
        fadeAges.clear();
        lastReportedCount = -1;
    }

    private void removeChunkObjects(Chunk chunk) {
        List<GameObject> objects = objectsByChunk.remove(chunk.pos());
        if (objects == null) {
            return;
        }
        for (GameObject object : objects) {
            scene.remove(object);
            object.mesh().destroy();
        }
    }
}
