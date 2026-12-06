package monospace.world.chunk;

import monospace.world.BlockType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Управление загруженными чанками: подгрузка вокруг камеры и выгрузка лишних.
 *
 * Чанки хранятся в трёхмерной сетке: по X и Z — горизонтальный радиус обзора,
 * по Y — радиус по вертикали. Отрицательные индексы допустимы, поэтому мир
 * продолжается и вверх, и вниз.
 *
 * Менеджер не занимается геометрией: он только отдаёт списки загруженных
 * и выгруженных чанков, а сетки строит вызывающая сторона.
 */
public final class ChunkManager implements BlockAccess {

    private final int sizeXZ;
    private final int sizeY;
    private final int radiusXZ;
    private final int radiusY;
    private final TerrainGenerator generator;

    private final Map<ChunkPos, Chunk> chunks = new HashMap<>();
    // Очереди событий: что загрузилось и что выгрузилось с прошлого кадра.
    private final List<Chunk> loaded = new ArrayList<>();
    private final Deque<Chunk> unloaded = new ArrayDeque<>();

    private ChunkPos center;

    public ChunkManager(TerrainGenerator generator, int sizeXZ, int sizeY, int radiusXZ, int radiusY) {
        this.generator = generator;
        this.sizeXZ = sizeXZ;
        this.sizeY = sizeY;
        this.radiusXZ = radiusXZ;
        this.radiusY = radiusY;
    }

    public int sizeXZ() {
        return sizeXZ;
    }

    public int sizeY() {
        return sizeY;
    }

    public int loadedCount() {
        return chunks.size();
    }

    /**
     * Пересчитывает набор чанков вокруг камеры.
     * Если камера осталась в том же чанке, работа не выполняется.
     */
    public void update(float cameraX, float cameraY, float cameraZ) {
        ChunkPos newCenter = ChunkPos.ofBlock(
                (int) Math.floor(cameraX),
                (int) Math.floor(cameraY),
                (int) Math.floor(cameraZ),
                sizeXZ, sizeY);

        if (newCenter.equals(center)) {
            return;
        }
        center = newCenter;

        loadAround(newCenter);
        unloadFar(newCenter);
    }

    private void loadAround(ChunkPos newCenter) {
        for (int dx = -radiusXZ; dx <= radiusXZ; dx++) {
            for (int dy = -radiusY; dy <= radiusY; dy++) {
                for (int dz = -radiusXZ; dz <= radiusXZ; dz++) {
                    ChunkPos pos = new ChunkPos(newCenter.x() + dx, newCenter.y() + dy, newCenter.z() + dz);
                    // Уже загруженный чанк не генерируется повторно.
                    if (chunks.containsKey(pos)) {
                        continue;
                    }
                    Chunk chunk = new Chunk(pos, sizeXZ, sizeY);
                    generator.generate(chunk);
                    chunks.put(pos, chunk);
                    loaded.add(chunk);
                }
            }
        }
    }

    private void unloadFar(ChunkPos newCenter) {
        Iterator<Map.Entry<ChunkPos, Chunk>> iterator = chunks.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<ChunkPos, Chunk> entry = iterator.next();
            ChunkPos pos = entry.getKey();
            boolean far = Math.abs(pos.x() - newCenter.x()) > radiusXZ
                    || Math.abs(pos.y() - newCenter.y()) > radiusY
                    || Math.abs(pos.z() - newCenter.z()) > radiusXZ;
            if (far) {
                unloaded.add(entry.getValue());
                iterator.remove();
            }
        }
    }

    // Загруженные с прошлого вызова чанки. Список очищается.
    public List<Chunk> takeLoaded() {
        if (loaded.isEmpty()) {
            return List.of();
        }
        List<Chunk> result = new ArrayList<>(loaded);
        loaded.clear();
        return result;
    }

    // Выгруженные с прошлого вызова чанки. Список очищается.
    public List<Chunk> takeUnloaded() {
        if (unloaded.isEmpty()) {
            return List.of();
        }
        List<Chunk> result = new ArrayList<>(unloaded);
        unloaded.clear();
        return result;
    }

    public TerrainGenerator generator() {
        return generator;
    }

    @Override
    public BlockType blockAt(int worldX, int worldY, int worldZ) {
        ChunkPos pos = ChunkPos.ofBlock(worldX, worldY, worldZ, sizeXZ, sizeY);
        Chunk chunk = chunks.get(pos);
        if (chunk != null) {
            int localX = worldX - chunk.worldMinX();
            int localY = worldY - chunk.worldMinY();
            int localZ = worldZ - chunk.worldMinZ();
            return chunk.get(localX, localY, localZ);
        }
        // Чанк ещё не загружен: отвечаем по правилам генерации. Так грани на
        // стыках не зависят от порядка подгрузки.
        return generator.blockAt(worldX, worldY, worldZ);
    }
}
