#version 460 core

out vec4 FragColor;

uniform sampler2D uScene;   // FBO со сценой (с мипмапами)
uniform sampler2D uGlyphs;  // атлас символов . : - = + * # % @
uniform vec2 uResolution;   // размер окна в пикселях
uniform float uCellSize;    // размер ячейки в пикселях
uniform int uPaletteIndex;

#define GLYPH_COUNT 10.0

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
    // Ячейка, в которой находится текущий пиксель, и позиция внутри неё (0..1).
    vec2 cell = floor(gl_FragCoord.xy / uCellSize);
    vec2 local = (gl_FragCoord.xy - cell * uCellSize) / uCellSize;

    // Средняя яркость ячейки: мип-уровень, где ячейка занимает примерно один тексель,
    // даёт усреднение по области без дорогого цикла по всем пикселям ячейки.
    float lod = max(log2(uCellSize), 0.0);
    vec2 cellCenterUv = (cell + 0.5) * uCellSize / uResolution;
    vec3 avg = textureLod(uScene, cellCenterUv, lod).rgb;

    // По яркости выбираем символ из набора (0 — самый «лёгкий», 9 — самый «плотный»).
    float lum = dot(avg, vec3(0.299, 0.587, 0.114));
    int idx = int(clamp(lum, 0.0, 0.9999) * GLYPH_COUNT);

    // Выбираем глиф из атласа; alpha — «маска» символа.
    vec2 glyphUv = vec2((float(idx) + local.x) / GLYPH_COUNT, local.y);
    float glyph = texture(uGlyphs, glyphUv).a;

    vec3 color = applyPalette(avg, uPaletteIndex);
    FragColor = vec4(color * glyph, 1.0);
}
