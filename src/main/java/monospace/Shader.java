package monospace;

import java.io.IOException;
import java.nio.FloatBuffer;

import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import static org.lwjgl.opengl.GL20.*;

public class Shader {
    private final String vertexSource;
    private final String fragmentSource;

    private final int vertexShader;
    private final int fragmentShader;
    private final int shaderProgram;

    public Shader() throws IOException {
        vertexSource = readShader("/shaders/basic.vert");
        fragmentSource = readShader("/shaders/basic.frag");

        vertexShader = glCreateShader(GL_VERTEX_SHADER);
        fragmentShader = glCreateShader(GL_FRAGMENT_SHADER);

        shaderProgram = glCreateProgram();

        compileProgram();
    }

    private void compileProgram() {
        // Vertex Shader
        glShaderSource(vertexShader, vertexSource);
        glCompileShader(vertexShader);
        checkCompile(vertexShader);

        // Fragment Shader
        glShaderSource(fragmentShader, fragmentSource);
        glCompileShader(fragmentShader);
        checkCompile(fragmentShader);

        // Shader Program
        glAttachShader(shaderProgram, vertexShader);
        glAttachShader(shaderProgram, fragmentShader);
        glLinkProgram(shaderProgram);
        checkLink(shaderProgram);

        glDetachShader(shaderProgram, vertexShader);
        glDetachShader(shaderProgram, fragmentShader);

        glDeleteShader(vertexShader);
        glDeleteShader(fragmentShader);

        System.out.println("Shader program loaded successfully!");
    }

    public void bind() {
        glUseProgram(shaderProgram);
    }

    public void unbind() {
        glUseProgram(0);
    }

    // Передаёт матрицу 4x4 в uniform-переменную шейдера. false — не транспонировать:
    // JOML хранит матрицу по столбцам, как этого и ждёт OpenGL.
    public void setMatrix4(String name, Matrix4fc matrix) {
        int location = glGetUniformLocation(shaderProgram, name);

        // Буфер во временной памяти стека — не создаём мусор для сборщика на каждый кадр.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buffer = stack.mallocFloat(16);
            matrix.get(buffer);
            glUniformMatrix4fv(location, false, buffer);
        }
    }

    public void setInt(String name, int value) {
        glUniform1i(glGetUniformLocation(shaderProgram, name), value);
    }

    public void setFloat(String name, float value) {
        glUniform1f(glGetUniformLocation(shaderProgram, name), value);
    }

    public void setVector3f(String name, Vector3f value) {
        glUniform3f(glGetUniformLocation(shaderProgram, name), value.x, value.y, value.z);
    }

    public void cleanup() {
        glDeleteProgram(shaderProgram);
    }

    private void checkCompile(int shader) {
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            throw new RuntimeException(
                    glGetShaderInfoLog(shader)
            );
        }
    }
    private void checkLink(int program) {
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            throw new RuntimeException(
                    glGetProgramInfoLog(program)
            );
        }
    }

    private String readShader(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream(path)) {
            if (stream == null) {
                throw new IOException("Shader not found: " + path);
            }

            return new String(stream.readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}