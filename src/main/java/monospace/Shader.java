package monospace;

import java.io.IOException;
import java.nio.FloatBuffer;

import org.joml.Matrix3f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import static org.lwjgl.opengl.GL20.*;

/**
 * Шейдерная программа из вершинного и фрагментного шейдера.
 * Поддерживает простой #include "file.glsl" — общие куски (например, палитры)
 * подставляются из resources/shaders, чтобы не дублировать код между шейдерами.
 */
public class Shader {
    private final int shaderProgram;

    private Shader(int shaderProgram) {
        this.shaderProgram = shaderProgram;
    }

    public static Shader load(String vertexResource, String fragmentResource) throws IOException {
        int vertexShader = compile(GL_VERTEX_SHADER, resolveIncludes(readShader(vertexResource)));
        int fragmentShader = compile(GL_FRAGMENT_SHADER, resolveIncludes(readShader(fragmentResource)));
        return new Shader(link(vertexShader, fragmentShader));
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            throw new RuntimeException("Shader compile error:\n" + glGetShaderInfoLog(shader));
        }
        return shader;
    }

    private static int link(int... shaders) {
        int program = glCreateProgram();
        for (int shader : shaders) {
            glAttachShader(program, shader);
        }
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            throw new RuntimeException("Shader program link error:\n" + glGetProgramInfoLog(program));
        }
        for (int shader : shaders) {
            glDetachShader(program, shader);
            glDeleteShader(shader);
        }
        return program;
    }

    // Подставляет содержимое файлов вместо строк вида #include "palette.glsl".
    private static String resolveIncludes(String source) throws IOException {
        StringBuilder result = new StringBuilder();
        for (String line : source.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#include") && trimmed.contains("\"")) {
                String name = trimmed.substring(trimmed.indexOf('"') + 1, trimmed.lastIndexOf('"'));
                result.append(readShader("/shaders/" + name)).append('\n');
            } else {
                result.append(line).append('\n');
            }
        }
        return result.toString();
    }

    public void bind() {
        glUseProgram(shaderProgram);
    }

    public void unbind() {
        glUseProgram(0);
    }

    public void setInt(String name, int value) {
        glUniform1i(location(name), value);
    }

    public void setFloat(String name, float value) {
        glUniform1f(location(name), value);
    }

    public void setVector3f(String name, Vector3f value) {
        glUniform3f(location(name), value.x, value.y, value.z);
    }

    public void setVector3f(String name, float x, float y, float z) {
        glUniform3f(location(name), x, y, z);
    }

    public void setVector2f(String name, float x, float y) {
        glUniform2f(location(name), x, y);
    }

    public void setIvec2(String name, int x, int y) {
        glUniform2i(location(name), x, y);
    }

    // Передаёт матрицу 4x4. false — не транспонировать: JOML хранит матрицу
    // по столбцам, как этого и ждёт OpenGL.
    public void setMatrix4(String name, Matrix4fc matrix) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buffer = stack.mallocFloat(16);
            matrix.get(buffer);
            glUniformMatrix4fv(location(name), false, buffer);
        }
    }

    // Передаёт матрицу 3x3 (например, normal-матрицу для освещения).
    public void setMatrix3(String name, Matrix3f matrix) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buffer = stack.mallocFloat(9);
            matrix.get(buffer);
            glUniformMatrix3fv(location(name), false, buffer);
        }
    }

    private int location(String name) {
        return glGetUniformLocation(shaderProgram, name);
    }

    public void cleanup() {
        glDeleteProgram(shaderProgram);
    }

    private static String readShader(String path) throws IOException {
        try (var stream = Shader.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IOException("Shader not found: " + path);
            }
            return new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
