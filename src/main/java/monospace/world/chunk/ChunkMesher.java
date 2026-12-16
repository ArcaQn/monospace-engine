package monospace.world.chunk;

import monospace.world.block.BlockAccess;
import monospace.gfx.MeshData;
import monospace.world.block.BlockType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Построение геометрии одного чанка.
 *
 * Рисуются только видимые грани: грань блока попадает в сетку, если сосед с этой
 * стороны — воздух. Соседей запрашиваем через {@link BlockAccess}, поэтому блоки
 * из соседних чанков учитываются, и на стыках не появляется лишних стенок.
 *
 * Результат — отдельная сетка на каждый тип блока: материал в сцене один на объект.
 */
public final class ChunkMesher {

    private ChunkMesher() {
    }

    public static Map<BlockType, MeshData> build(Chunk chunk, BlockAccess access) {
        if (chunk.isEmpty()) {
            return Map.of();
        }

        Map<BlockType, FaceBuilder> builders = new LinkedHashMap<>();
        for (BlockType type : BlockType.values()) {
            if (type.solid()) {
                builders.put(type, new FaceBuilder());
            }
        }

        int baseX = chunk.worldMinX();
        int baseY = chunk.worldMinY();
        int baseZ = chunk.worldMinZ();

        // Перебираем только диапазон, где есть блоки: пустые слои пропускаются.
        for (int localY = chunk.minSolidY(); localY <= chunk.maxSolidY(); localY++) {
            for (int localZ = 0; localZ < chunk.sizeXZ(); localZ++) {
                for (int localX = 0; localX < chunk.sizeXZ(); localX++) {
                    BlockType type = chunk.get(localX, localY, localZ);
                    if (!type.solid()) {
                        continue;
                    }

                    FaceBuilder builder = builders.get(type);
                    int wx = baseX + localX;
                    int wy = baseY + localY;
                    int wz = baseZ + localZ;

                    // Соседей внутри этого же чанка читаем напрямую, а за его
                    // пределами спрашиваем мир: так на стыках нет лишних стенок.
                    if (!isSolid(chunk, access, localX, localY + 1, localZ)) {
                        addFace(builder, wx, wy + 1, wz, 1, 0, 0, 0, 0, 1);
                    }
                    if (!isSolid(chunk, access, localX, localY - 1, localZ)) {
                        addFace(builder, wx, wy, wz, 1, 0, 0, 0, 0, 1);
                    }
                    if (!isSolid(chunk, access, localX + 1, localY, localZ)) {
                        addFace(builder, wx + 1, wy, wz, 0, 1, 0, 0, 0, 1);
                    }
                    if (!isSolid(chunk, access, localX - 1, localY, localZ)) {
                        addFace(builder, wx, wy, wz + 1, 0, 1, 0, 0, 0, -1);
                    }
                    if (!isSolid(chunk, access, localX, localY, localZ + 1)) {
                        addFace(builder, wx + 1, wy, wz + 1, 0, 1, 0, -1, 0, 0);
                    }
                    if (!isSolid(chunk, access, localX, localY, localZ - 1)) {
                        addFace(builder, wx, wy, wz, 0, 1, 0, 1, 0, 0);
                    }
                }
            }
        }

        Map<BlockType, MeshData> result = new LinkedHashMap<>();
        builders.forEach((type, builder) -> {
            if (builder.vertexCount() > 0) {
                result.put(type, builder.toMeshData());
            }
        });
        return result;
    }

    // Проверка соседа по локальным координатам: внутри чанка читаем массив,
    // снаружи — спрашиваем мир. Это заметно дешевле, чем искать чанк на каждый блок.
    private static boolean isSolid(Chunk chunk, BlockAccess access, int localX, int localY, int localZ) {
        int sizeXZ = chunk.sizeXZ();
        if (localX >= 0 && localX < sizeXZ && localY >= 0 && localY < chunk.sizeY()
                && localZ >= 0 && localZ < sizeXZ) {
            return chunk.get(localX, localY, localZ).solid();
        }
        return access.blockAt(
                chunk.worldMinX() + localX,
                chunk.worldMinY() + localY,
                chunk.worldMinZ() + localZ).solid();
    }

    /**
     * Добавляет квадратную грань. Точка (ox, oy, oz) — угол, векторы (u) и (v) —
     * две стороны квадрата; они же задают текстурные координаты.
     */
    private static void addFace(FaceBuilder builder,
                                float ox, float oy, float oz,
                                float ux, float uy, float uz,
                                float vx, float vy, float vz) {
        int first = builder.vertex(ox, oy, oz, 0.0f, 0.0f);
        builder.vertex(ox + ux, oy + uy, oz + uz, 1.0f, 0.0f);
        builder.vertex(ox + ux + vx, oy + uy + vy, oz + uz + vz, 1.0f, 1.0f);
        builder.vertex(ox + vx, oy + vy, oz + vz, 0.0f, 1.0f);

        builder.triangle(first, first + 1, first + 2);
        builder.triangle(first, first + 2, first + 3);
    }

    // Накопитель вершин и индексов одного типа блока.
    private static final class FaceBuilder {
        private final List<Float> positions = new ArrayList<>();
        private final List<Float> uvs = new ArrayList<>();
        private final List<Integer> indices = new ArrayList<>();

        int vertexCount() {
            return positions.size() / 3;
        }

        int vertex(float x, float y, float z, float u, float v) {
            positions.add(x);
            positions.add(y);
            positions.add(z);
            uvs.add(u);
            uvs.add(v);
            return vertexCount() - 1;
        }

        void triangle(int a, int b, int c) {
            indices.add(a);
            indices.add(b);
            indices.add(c);
        }

        MeshData toMeshData() {
            float[] positionArray = new float[positions.size()];
            for (int i = 0; i < positionArray.length; i++) {
                positionArray[i] = positions.get(i);
            }
            float[] uvArray = new float[uvs.size()];
            for (int i = 0; i < uvArray.length; i++) {
                uvArray[i] = uvs.get(i);
            }
            int[] indexArray = new int[indices.size()];
            for (int i = 0; i < indexArray.length; i++) {
                indexArray[i] = indices.get(i);
            }
            return new MeshData(positionArray, uvArray, indexArray);
        }
    }
}
