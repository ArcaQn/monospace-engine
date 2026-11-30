package monospace;

/**
 * Данные сетки на стороне CPU, до загрузки в видеопамять.
 * Mesh строит из них буферы OpenGL. Поля могут быть null, если
 * у модели нет нормалей, UV или индексов.
 */
public class MeshData {
    public final float[] positions; // x, y, z на каждую вершину
    public final float[] normals;   // x, y, z на каждую вершину (может быть null)
    public final float[] uvs;       // u, v на каждую вершину (может быть null)
    public final int[] indices;     // индексы треугольников (может быть null)

    public MeshData(float[] positions, float[] normals, float[] uvs, int[] indices) {
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
        this.indices = indices;
    }
}
