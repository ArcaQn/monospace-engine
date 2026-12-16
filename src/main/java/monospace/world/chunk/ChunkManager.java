package monospace.world.chunk;

import monospace.world.block.BlockAccess;
import monospace.world.block.BlockPos;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;
import monospace.world.block.BlockType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    private final int loadBudget;
    private final WorldGenerator generator;
    private final List<WorldStructure> features;

    private final Map<ChunkPos, Chunk> chunks = new HashMap<>();
    // Очереди событий: что загрузилось и что выгрузилось с прошлого кадра.
    private final List<Chunk> loaded = new ArrayList<>();
    private final Deque<Chunk> unloaded = new ArrayDeque<>();
    // Чанки, у которых изменились блоки и которым нужно пересобрать геометрию.
    private final Set<ChunkPos> dirty = new LinkedHashSet<>();
    // Очередь недостающих чанков: генерируем не весь радиус за кадр.
    private final Deque<ChunkPos> loadQueue = new ArrayDeque<>();
    // Изменения игрока по чанкам: переживают выгрузку. Ключ — позиция блока.
    // Хранятся только изменённые блоки, а не весь чанк.
    private final Map<ChunkPos, Map<BlockPos, BlockType>> edits = new HashMap<>();

    private ChunkPos center;

    public ChunkManager(WorldGenerator generator, int sizeXZ, int sizeY, int radiusXZ, int radiusY) {
        this(generator, List.of(), sizeXZ, sizeY, radiusXZ, radiusY, Integer.MAX_VALUE);
    }

    public ChunkManager(WorldGenerator generator, List<WorldStructure> features,
                        int sizeXZ, int sizeY, int radiusXZ, int radiusY) {
        this(generator, features, sizeXZ, sizeY, radiusXZ, radiusY, Integer.MAX_VALUE);
    }

    public ChunkManager(WorldGenerator generator, List<WorldStructure> features,
                        int sizeXZ, int sizeY, int radiusXZ, int radiusY, int loadBudget) {
        this.generator = generator;
        this.features = List.copyOf(features);
        this.sizeXZ = sizeXZ;
        this.sizeY = sizeY;
        this.radiusXZ = radiusXZ;
        this.radiusY = radiusY;
        this.loadBudget = Math.max(1, loadBudget);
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

        if (!newCenter.equals(center)) {
            center = newCenter;
            rebuildLoadQueue(newCenter);
            unloadFar(newCenter);
        }

        // Даже если камера стоит на месте, очередь продолжает загружаться
        // порциями: это не даёт одному кадру сгенерировать весь радиус.
        processLoadQueue();
    }

    private void rebuildLoadQueue(ChunkPos newCenter) {
        loadQueue.clear();
        List<ChunkPos> pending = new ArrayList<>();
        for (int dx = -radiusXZ; dx <= radiusXZ; dx++) {
            for (int dy = -radiusY; dy <= radiusY; dy++) {
                for (int dz = -radiusXZ; dz <= radiusXZ; dz++) {
                    ChunkPos pos = new ChunkPos(newCenter.x() + dx,
                            newCenter.y() + dy, newCenter.z() + dz);
                    if (!chunks.containsKey(pos)) {
                        pending.add(pos);
                    }
                }
            }
        }
        pending.sort(Comparator.comparingInt(pos -> distanceSquared(pos, newCenter)));
        loadQueue.addAll(pending);
    }

    private void processLoadQueue() {
        int processed = 0;
        while (!loadQueue.isEmpty() && processed < loadBudget) {
            ChunkPos pos = loadQueue.poll();
            if (chunks.containsKey(pos)) {
                continue;
            }
            if (center != null && (Math.abs(pos.x() - center.x()) > radiusXZ
                    || Math.abs(pos.y() - center.y()) > radiusY
                    || Math.abs(pos.z() - center.z()) > radiusXZ)) {
                continue;
            }
            generateChunk(pos);
            processed++;
        }
    }

    private void generateChunk(ChunkPos pos) {
        Chunk chunk = new Chunk(pos, sizeXZ, sizeY);
        generator.generate(chunk);
        // Объекты и структуры применяются после рельефа и до правок
        // игрока: игрок всегда может перекрыть сгенерированное.
        for (WorldStructure feature : features) {
            feature.generate(chunk, this);
        }
        // Возвращаем изменения игрока: иначе постройки исчезали бы
        // после выгрузки и повторной загрузки чанка.
        applyEdits(chunk);
        chunks.put(pos, chunk);
        loaded.add(chunk);
    }

    private static int distanceSquared(ChunkPos a, ChunkPos b) {
        int dx = a.x() - b.x();
        int dy = a.y() - b.y();
        int dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz;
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

    // Правки игрока по чанкам. Нужны для будущего сохранения мира;
    // читать их следует только для сериализации.
    public Map<ChunkPos, Map<BlockPos, BlockType>> edits() {
        return edits;
    }

    public WorldGenerator generator() {
        return generator;
    }

    // Выгружает все чанки, но сохраняет правки игрока. Нужно при переходе
    // в другой мир: состояние мира остаётся, а память и меши освобождаются.
    public void clearLoaded() {
        chunks.clear();
        loaded.clear();
        unloaded.clear();
        dirty.clear();
        loadQueue.clear();
        center = null;
    }

    public Chunk chunkAt(ChunkPos pos) {
        return chunks.get(pos);
    }

    // Записывает сохранённые изменения игрока в только что сгенерированный чанк.
    private void applyEdits(Chunk chunk) {
        Map<BlockPos, BlockType> chunkEdits = edits.get(chunk.pos());
        if (chunkEdits == null || chunkEdits.isEmpty()) {
            return;
        }
        for (Map.Entry<BlockPos, BlockType> entry : chunkEdits.entrySet()) {
            BlockPos block = entry.getKey();
            chunk.set(block.x() - chunk.worldMinX(),
                    block.y() - chunk.worldMinY(),
                    block.z() - chunk.worldMinZ(),
                    entry.getValue());
        }
    }

    /**
     * Меняет блок в мире. Возвращает false, если чанк не загружен или блок уже такой.
     *
     * Изменение помечает грязным не только свой чанк, но и соседей, если блок
     * стоит на границе: у соседа тоже меняется видимость грани.
     */
    public boolean setBlock(int worldX, int worldY, int worldZ, BlockType type) {
        ChunkPos pos = ChunkPos.ofBlock(worldX, worldY, worldZ, sizeXZ, sizeY);
        Chunk chunk = chunks.get(pos);
        if (chunk == null) {
            return false;
        }

        int localX = worldX - chunk.worldMinX();
        int localY = worldY - chunk.worldMinY();
        int localZ = worldZ - chunk.worldMinZ();
        if (chunk.get(localX, localY, localZ) == type) {
            return false;
        }

        chunk.set(localX, localY, localZ, type);
        // Запоминаем изменение: оно должно пережить выгрузку чанка.
        edits.computeIfAbsent(pos, key -> new HashMap<>())
                .put(new BlockPos(worldX, worldY, worldZ), type);
        markDirty(pos);
        markNeighbourChunksDirty(pos, localX, localY, localZ);
        return true;
    }

    // Блок на границе чанка: сосед тоже нужно перестроить, у него меняется грань.
    private void markNeighbourChunksDirty(ChunkPos pos, int localX, int localY, int localZ) {
        if (localX == 0) {
            markDirty(new ChunkPos(pos.x() - 1, pos.y(), pos.z()));
        }
        if (localX == sizeXZ - 1) {
            markDirty(new ChunkPos(pos.x() + 1, pos.y(), pos.z()));
        }
        if (localY == 0) {
            markDirty(new ChunkPos(pos.x(), pos.y() - 1, pos.z()));
        }
        if (localY == sizeY - 1) {
            markDirty(new ChunkPos(pos.x(), pos.y() + 1, pos.z()));
        }
        if (localZ == 0) {
            markDirty(new ChunkPos(pos.x(), pos.y(), pos.z() - 1));
        }
        if (localZ == sizeXZ - 1) {
            markDirty(new ChunkPos(pos.x(), pos.y(), pos.z() + 1));
        }
    }

    private void markDirty(ChunkPos pos) {
        if (chunks.containsKey(pos)) {
            dirty.add(pos);
        }
    }

    // Чанки, которым нужно пересобрать сетку. Список очищается.
    public List<ChunkPos> takeDirty() {
        if (dirty.isEmpty()) {
            return List.of();
        }
        List<ChunkPos> result = new ArrayList<>(dirty);
        dirty.clear();
        return result;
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
        // Чанк ещё не загружен: сначала смотрим изменения игрока, потом генератор.
        // Так новый блок остаётся видимым и за границей загруженного радиуса.
        Map<BlockPos, BlockType> chunkEdits = edits.get(pos);
        if (chunkEdits != null) {
            BlockType edited = chunkEdits.get(new BlockPos(worldX, worldY, worldZ));
            if (edited != null) {
                return edited;
            }
        }
        return generator.blockAt(worldX, worldY, worldZ);
    }
}
