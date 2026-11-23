#version 460 core

layout (location = 0) in vec3 aPos;

// Model — где объект стоит в мире, View — где камера, Projection — как
// превратить 3D в 2D с перспективой. Порядок умножения важен: справа налево.
uniform mat4 uModel;
uniform mat4 uView;
uniform mat4 uProjection;

void main()
{
    gl_Position = uProjection * uView * uModel * vec4(aPos, 1.0);
}
