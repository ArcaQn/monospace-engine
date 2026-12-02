#version 460 core

in vec2 vUv;

out vec4 FragColor;

uniform sampler2D uTexture;
uniform int uPaletteIndex;

vec3 applyPalette(vec3 c, int index) {
    if (index == 1) {
        float g = dot(c, vec3(0.299, 0.587, 0.114));
        return vec3(g);
    }
    if (index == 2) {
        return vec3(c.r, c.g * 0.62, c.b * 0.28);
    }
    if (index == 3) {
        return vec3(c.r * 0.4, c.g * 0.75, c.b);
    }
    if (index == 4) {
        float g = dot(c, vec3(0.299, 0.587, 0.114));
        return vec3(g * 0.25, g, g * 0.25);
    }
    return c;
}

void main()
{
    vec3 color = texture(uTexture, vUv).rgb;
    FragColor = vec4(applyPalette(color, uPaletteIndex), 1.0);
}
