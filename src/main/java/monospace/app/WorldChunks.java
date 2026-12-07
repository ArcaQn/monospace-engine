package monospace.app;

import monospace.gfx.BlockMaterials;
import monospace.gfx.Material;
import monospace.gfx.Mesh;
import monospace.gfx.MeshData;
import monospace.scene.GameObject;
import monospace.scene.Scene;
import monospace.world.BlockType;
import monospace.world.chunk.Chunk;
import monospace.world.chunk.ChunkManager;
import monospace.world.chunk.ChunkMesher;
import monospace.world.chunk.ChunkPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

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

    // Объекты сцены по чанкам: при выгрузке нужно знать, что именно удалять.
    private final Map<ChunkPos, List<GameObject>> objectsByChunk = new HashMap<>();
    // Материал на тип блока общий для всех чанков.
    private final Map<BlockType, Material> materials = new LinkedHashMap<>();

    private int lastReportedCount = -1;

    public WorldChunks(ChunkManager manager, Scene scene) {
        this.manager = manager;
        this.scene = scene;

        for (BlockType type : BlockType.values()) {
            if (type.solid()) {
                materials.put(type, BlockMaterials.create(type));
            }
        }
    }

    public ChunkManager manager() {
        return manager;
    }

    // Вызывается каждый кадр: подгружает и выгружает чанки вокруг камеры.
    public void update(float cameraX, float cameraY, float cameraZ) {
        manager.update(cameraX, cameraY, cameraZ);

        List<Chunk> loaded = manager.takeLoaded();
        for (Chunk chunk : loaded) {
            addChunkObjects(chunk);
        }

        List<Chunk> unloaded = manager.takeUnloaded();
        for (Chunk chunk : unloaded) {
            removeChunkObjects(chunk);
        }

        // Изменённые блоки: пересобираем геометрию только затронутых чанков.
        for (ChunkPos pos : manager.takeDirty()) {
            Chunk chunk = manager.chunkAt(pos);
            if (chunk != null) {
                removeChunkObjects(chunk);
                addChunkObjects(chunk);
            }
        }

        int count = manager.loadedCount();
        if (count != lastReportedCount) {
            lastReportedCount = count;
            System.out.println("Chunks loaded: " + count);
        }
    }

    private void addChunkObjects(Chunk chunk) {
        Map<BlockType, MeshData> meshes = ChunkMesher.build(chunk, manager);
        List<GameObject> objects = new ArrayList<>();

        for (Map.Entry<BlockType, MeshData> entry : meshes.entrySet()) {
            BlockType type = entry.getKey();
            GameObject object = new GameObject("chunk_" + chunk.pos() + "_" + type.name());
            object.setMesh(new Mesh(entry.getValue()));
            object.setMaterial(materials.get(type));
            // Материал блока может светиться, но сам чанк источником света не является:
            // иначе один светящийся блок превратил бы в лампу весь чанк.
            object.setEmitsLight(false);
            scene.add(object);
            objects.add(object);
        }

        objectsByChunk.put(chunk.pos(), objects);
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
