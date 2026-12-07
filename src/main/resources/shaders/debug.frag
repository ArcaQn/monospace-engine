#version 460 core

in vec2 vUv;
out vec4 FragColor;

uniform sampler2D uText;   // панель с текстом
uniform vec2 uOffset;      // левый нижний угол панели в UV
uniform vec2 uScale;       // размер панели в UV

void main()
{
    vec2 uv = (vUv - uOffset) / uScale;
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
        discard;
    }
    vec4 color = texture(uText, uv);
    if (color.a < 0.01) {
        discard;
    }
    FragColor = color;
}
