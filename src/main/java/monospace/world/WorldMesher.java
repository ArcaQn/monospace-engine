package monospace.world;

import monospace.gfx.MeshData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Превращает блоки мира в полигональные сетки — по одной на каждый тип блока.
 *
 * Рисуются только те грани, которые видны: грань блока попадает в сетку, если
 * сосед с этой стороны — воздух. Внутренние блоки не создают геометрию, поэтому
 * вершин получается во много раз меньше, чем блоков.
 *
 * Разделение по типам нужно потому, что материал в сцене один на объект:
 * трава, грунт и камень получают разные цвета.
 */
public final class WorldMesher {

    private WorldMesher() {
    }

    public static Map<BlockType, MeshData> build(World world) {
        Map<BlockType, FaceBuilder> builders = new LinkedHashMap<>();
        for (BlockType type : BlockType.values()) {
            if (type.solid()) {
                builders.put(type, new FaceBuilder());
            }
        }

        for (int x = 0; x < world.sizeX(); x++) {
            for (int z = 0; z < world.sizeZ(); z++) {
                for (int y = 0; y < world.maxHeight(); y++) {
                    BlockType type = world.blockAt(x, y, z);
                    if (!type.solid()) {
                        continue;
                    }

                    FaceBuilder builder = builders.get(type);
                    float px = world.originX() + x;
                    float py = world.originY() + y;
                    float pz = world.originZ() + z;

                    // Верхняя грань: сосед сверху — воздух.
                    if (!world.blockAt(x, y + 1, z).solid()) {
                        addFace(builder, px, py + 1, pz, 1, 0, 0, 0, 0, 1);
                    }
                    // Нижняя грань: самый низ мира не рисуем, там всё равно пустота.
                    if (y > 0 && !world.blockAt(x, y - 1, z).solid()) {
                        addFace(builder, px, py, pz, 1, 0, 0, 0, 0, 1);
                    }
                    // Боковые грани.
                    if (!world.blockAt(x + 1, y, z).solid()) {
                        addFace(builder, px + 1, py, pz, 0, 1, 0, 0, 0, 1);
                    }
                    if (!world.blockAt(x - 1, y, z).solid()) {
                        addFace(builder, px, py, pz + 1, 0, 1, 0, 0, 0, -1);
                    }
                    if (!world.blockAt(x, y, z + 1).solid()) {
                        addFace(builder, px + 1, py, pz + 1, 0, 1, 0, -1, 0, 0);
                    }
                    if (!world.blockAt(x, y, z - 1).solid()) {
                        addFace(builder, px, py, pz, 0, 1, 0, 1, 0, 0);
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

    /**
     * Добавляет квадратную грань. Точка (ox, oy, oz) — один из углов,
     * векторы (u) и (v) задают две стороны квадрата, они же задают и UV.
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

    // Набор вершин и индексов одного типа блока.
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
