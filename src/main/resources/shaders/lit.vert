#version 460 core

layout (location = 0) in vec3 aPos;
layout (location = 1) in vec3 aNormal;
layout (location = 2) in vec2 aTexCoord;

// Model — где объект стоит в мире, View — где камера, Projection — перспектива.
uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProjection;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vTexCoord;

void main()
{
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    // Нормаль передаём как есть: она уже сглажена на CPU в загрузчике.
    // (В демо модели без вращения/масштаба, поэтому нормаль-матрица не нужна.)
    vNormal = aNormal;
    vTexCoord = aTexCoord;
    gl_Position = uProjection * uView * world;
}
