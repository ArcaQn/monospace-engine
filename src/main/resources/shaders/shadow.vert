#version 460 core

layout (location = 0) in vec3 aPos;

uniform mat4 uModel;
uniform mat4 uLightViewProjection;

void main()
{
    // Теневой проходу нужна только позиция — записываем глубину со стороны света.
    gl_Position = uLightViewProjection * uModel * vec4(aPos, 1.0);
}
