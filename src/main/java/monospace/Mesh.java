package monospace;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * GPU-представление сетки: загружает MeshData в видеопамять один раз.
 * Атрибуты: 0 — позиция, 1 — нормаль, 2 — текстурные координаты.
 * Рисует через индексы (EBO), если они есть, иначе как обычный массив вершин.
 */
public class Mesh {
    private final MeshData data;
    private final int vao;
    private final int positionVbo;
    private final int normalVbo;
    private final int uvVbo;
    private final int ebo;

    private final int vertexCount;
    private final int indexCount;
    private final boolean indexed;

    public Mesh(MeshData data) {
        this.data = data;
        vertexCount = data.positions.length / 3;
        indexed = data.indices != null && data.indices.length > 0;
        indexCount = indexed ? data.indices.length : 0;

        vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);

        positionVbo = upload(data.positions, 0, 3);
        normalVbo = data.normals != null ? upload(data.normals, 1, 3) : 0;
        uvVbo = data.uvs != null ? upload(data.uvs, 2, 2) : 0;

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

    public void draw() {
        GL30.glBindVertexArray(vao);
        if (indexed) {
            GL11.glDrawElements(GL11.GL_TRIANGLES, indexCount, GL11.GL_UNSIGNED_INT, 0L);
        } else {
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertexCount);
        }
        GL30.glBindVertexArray(0);
    }

    // CPU-данные сетки — нужны трассировщику лучей для построения треугольников.
    public MeshData meshData() {
        return data;
    }

    public void destroy() {
        GL15.glDeleteBuffers(positionVbo);
        if (normalVbo != 0) {
            GL15.glDeleteBuffers(normalVbo);
        }
        if (uvVbo != 0) {
            GL15.glDeleteBuffers(uvVbo);
        }
        if (ebo != 0) {
            GL15.glDeleteBuffers(ebo);
        }
        GL30.glDeleteVertexArrays(vao);
    }
}
