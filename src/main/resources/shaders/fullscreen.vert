#version 460 core

out vec2 vUv;

void main()
{
    // Один треугольник на весь экран; позиция считается из gl_VertexID,
    // поэтому отдельный VBO не нужен — нужен только пустой VAO.
    vec2 pos = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2)) * 2.0 - 1.0;
    vUv = pos * 0.5 + 0.5;
    gl_Position = vec4(pos, 0.0, 1.0);
}
