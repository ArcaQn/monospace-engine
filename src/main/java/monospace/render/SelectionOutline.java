package monospace.render;

import monospace.camera.Camera;
import monospace.gfx.Shader;
import monospace.world.SelectionBox;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.glEnableVertexAttribArray;
import static org.lwjgl.opengl.GL20.glVertexAttribPointer;
import static org.lwjgl.opengl.GL30.glBindVertexArray;
import static org.lwjgl.opengl.GL30.glDeleteVertexArrays;
import static org.lwjgl.opengl.GL30.glGenVertexArrays;

/**
 * Контур выделенной области. Рисуется линиями поверх готового кадра,
 * поэтому виден и в ASCII-, и в полигональном режиме.
 */
public final class SelectionOutline {

    // 12 рёбер единичного куба от (0,0,0) до (1,1,1).
    private static final int[][] EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private final Shader shader;
    private final int vao;
    private final int vbo;
    private final Matrix4f model = new Matrix4f();

    public SelectionOutline() throws IOException {
        shader = Shader.load("/shaders/selection.vert", "/shaders/selection.frag");
        vao = glGenVertexArrays();
        vbo = glGenBuffers();

        float[] corners = {
                0f, 0f, 0f,
                1f, 0f, 0f,
                1f, 1f, 0f,
                0f, 1f, 0f,
                0f, 0f, 1f,
                1f, 0f, 1f,
                1f, 1f, 1f,
                0f, 1f, 1f
        };

        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer vertices = stack.mallocFloat(EDGES.length * 2 * 3);
            for (int[] edge : EDGES) {
                for (int index : edge) {
                    vertices.put(corners[index * 3]);
                    vertices.put(corners[index * 3 + 1]);
                    vertices.put(corners[index * 3 + 2]);
                }
            }
            vertices.flip();

            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 0, 0L);
            glEnableVertexAttribArray(0);
            glBindVertexArray(0);
            glBindBuffer(GL_ARRAY_BUFFER, 0);
        }
    }

    public void render(Camera camera, SelectionBox selection) {
        if (selection == null) {
            return;
        }

        model.identity()
                .translate(selection.minX(), selection.minY(), selection.minZ())
                .scale(selection.sizeX(), selection.sizeY(), selection.sizeZ());

        glDisable(GL_DEPTH_TEST);
        glLineWidth(2.0f);

        shader.bind();
        shader.setMatrix4("uModel", model);
        shader.setMatrix4("uView", camera.viewMatrix());
        shader.setMatrix4("uProjection", camera.projectionMatrix());
        shader.setVector3f("uColor", 1.0f, 0.85f, 0.2f);

        glBindVertexArray(vao);
        glDrawArrays(GL_LINES, 0, EDGES.length * 2);
        glBindVertexArray(0);

        shader.unbind();
        glLineWidth(1.0f);
        glEnable(GL_DEPTH_TEST);
    }

    public void destroy() {
        shader.cleanup();
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
    }
}
