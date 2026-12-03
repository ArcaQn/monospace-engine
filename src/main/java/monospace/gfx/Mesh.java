package monospace.gfx;

import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * GPU-представление сетки: загружает MeshData в видеопамять один раз.
 * Атрибуты: 0 — позиция, 1 — текстурные координаты (нормали не нужны:
 * шейдер считает плоскую нормаль из производных мировой позиции).
 */
public class Mesh {
    private final int vao;
    private final int positionVbo;
    private final int uvVbo;
    private final int ebo;

    private final int vertexCount;
    private final int indexCount;
    private final boolean indexed;

    // Локальный AABB (minX, minY, minZ, maxX, maxY, maxZ) — для карты теней.
    private final float[] localBounds;

    public Mesh(MeshData data) {
        vertexCount = data.positions.length / 3;
        indexed = data.indices != null && data.indices.length > 0;
        indexCount = indexed ? data.indices.length : 0;

        localBounds = computeLocalBounds(data.positions);

        vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);

        positionVbo = upload(data.positions, 0, 3);
        uvVbo = data.uvs != null ? upload(data.uvs, 1, 2) : 0;

        if (indexed) {
            ebo = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, data.indices, GL15.GL_STATIC_DRAW);
        } else {
            ebo = 0;
        }

        GL30.glBindVertexArray(0);
    }

    // Загружает массив float в отдельный VBO и настраивает атрибут.
    private int upload(float[] data, int attributeIndex, int componentCount) {
        int vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        GL20.glVertexAttribPointer(attributeIndex, componentCount, GL11.GL_FLOAT, false,
                componentCount * Float.BYTES, 0L);
        GL20.glEnableVertexAttribArray(attributeIndex);
        return vbo;
    }

    private static float[] computeLocalBounds(float[] positions) {
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < positions.length; i += 3) {
            float x = positions[i], y = positions[i + 1], z = positions[i + 2];
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }
        return new float[] {minX, minY, minZ, maxX, maxY, maxZ};
    }

    // Мировой AABB: 8 углов локального AABB прогоняем через матрицу объекта.
    public float[] worldBounds(Matrix4fc world) {
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        Vector3f p = new Vector3f();
        for (int i = 0; i < 8; i++) {
            p.set(
                    (i & 1) == 0 ? localBounds[0] : localBounds[3],
                    (i & 2) == 0 ? localBounds[1] : localBounds[4],
                    (i & 4) == 0 ? localBounds[2] : localBounds[5]);
            world.transformPosition(p);
            minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x);
            minY = Math.min(minY, p.y); maxY = Math.max(maxY, p.y);
            minZ = Math.min(minZ, p.z); maxZ = Math.max(maxZ, p.z);
        }
        return new float[] {minX, minY, minZ, maxX, maxY, maxZ};
    }

    public void draw() {
        GL30.glBindVertexArray(vao);
        if (indexed) {
            GL11.glDrawElements(GL11.GL_TRIANGLES, indexCount, GL11.GL_UNSIGNED_INT, 0L);
        } else {
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertexCount);
        }
        GL30.glBindVertexArray(0);
    }

    public void destroy() {
        GL15.glDeleteBuffers(positionVbo);
        if (uvVbo != 0) {
            GL15.glDeleteBuffers(uvVbo);
        }
        if (ebo != 0) {
            GL15.glDeleteBuffers(ebo);
        }
        GL30.glDeleteVertexArrays(vao);
    }
}
