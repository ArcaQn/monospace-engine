package monospace.gfx;

/**
 * Данные сетки на стороне CPU, до загрузки в видеопамять.
 * Mesh строит из них буферы OpenGL. UV и индексы могут отсутствовать.
 */
public class MeshData {
    public final float[] positions; // x, y, z на каждую вершину
    public final float[] uvs;       // u, v на каждую вершину (может быть null)
    public final int[] indices;     // индексы треугольников (может быть null)

    public MeshData(float[] positions, float[] uvs, int[] indices) {
        this.positions = positions;
        this.uvs = uvs;
        this.indices = indices;
    }
}
