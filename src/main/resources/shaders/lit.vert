#version 460 core

layout (location = 0) in vec3 aPos;
layout (location = 1) in vec2 aTexCoord;

// Model — где объект стоит в мире, View — где камера, Projection — перспектива.
uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProjection;
// Матрица света: нужна, чтобы во фрагментном шейдере сравнить глубину с картой теней.
uniform mat4 uLightViewProjection;

out vec3 vWorldPos;
out vec2 vTexCoord;
out vec4 vLightSpacePos;

void main()
{
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    vTexCoord = aTexCoord;
    vLightSpacePos = uLightViewProjection * world;
    gl_Position = uProjection * uView * world;
}
