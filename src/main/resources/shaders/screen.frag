#version 460 core

in vec2 vUv;

out vec4 FragColor;

uniform sampler2D uTexture;

void main()
{
    FragColor = vec4(texture(uTexture, vUv).rgb, 1.0);
}
