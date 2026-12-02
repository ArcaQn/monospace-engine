#version 460 core

out vec4 FragColor;

uniform sampler2D uScene;   // текстура сцены (FBO или результат трассировки)
uniform sampler2D uGlyphs;  // атлас символов . : - = + * # % @
uniform vec2 uResolution;   // разрешение текстуры-источника в пикселях
uniform vec2 uWindowRes;    // разрешение окна в пикселях
uniform float uCellSize;    // размер ячейки в пикселях источника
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
    // UV текущего пикселя в окне (0..1) — так раскладка не зависит от разрешения окна.
    vec2 uv = gl_FragCoord.xy / uWindowRes;
    // Ячейка (в координатах источника) и позиция внутри неё.
    vec2 cellCount = uResolution / uCellSize;
    vec2 cell = floor(uv * cellCount);
    vec2 local = fract(uv * cellCount);

    // Средняя яркость ячейки: мип-уровень, где ячейка занимает ~ один тексель.
    float lod = max(log2(uCellSize), 0.0);
    vec2 cellCenterUv = (cell + 0.5) / cellCount;
    vec3 avg = textureLod(uScene, cellCenterUv, lod).rgb;

    float lum = dot(avg, vec3(0.299, 0.587, 0.114));

    // Пустота (очень тёмный фон) — без символа, просто чёрный.
    if (lum < 0.05) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Гамма-коррекция яркости: осветляет затемнённые участки, грани становятся видны.
    float lumBright = pow(min(lum, 1.0), 0.7);
    int idx = int(clamp(lumBright, 0.0, 0.9999) * GLYPH_COUNT);

    // Глиф из атласа; alpha — маска символа.
    vec2 glyphUv = vec2((float(idx) + local.x) / GLYPH_COUNT, local.y);
    float glyph = texture(uGlyphs, glyphUv).a;

    vec3 color = applyPalette(pow(avg, vec3(0.7)), uPaletteIndex);
    FragColor = vec4(color * glyph, 1.0);
}
