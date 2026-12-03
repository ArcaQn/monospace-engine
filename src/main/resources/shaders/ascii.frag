#version 460 core

out vec4 FragColor;

uniform sampler2D uScene;   // текстура сцены (FBO или результат трассировки)
uniform sampler2D uGlyphs;  // атлас символов . : - = + * # % @
uniform vec2 uResolution;   // разрешение текстуры-источника в пикселях
uniform vec2 uWindowRes;    // разрешение окна в пикселях
uniform float uCellSize;    // размер ячейки в пикселях источника
uniform int uPaletteIndex;
// Компенсация яркости: глиф занимает лишь часть ячейки, поэтому без усиления
// ASCII-картинка выглядит заметно темнее полигональной.
uniform float uGlyphGain;   // усиление маски символа
uniform float uBackground;  // подсветка подложки ячейки (0 — чистый чёрный фон)
uniform float uExposure;    // общая яркость после композиции
uniform float uGlyphInset;  // отступ от границ ячейки атласа (доля текстуры)

#define GLYPH_COUNT 10.0

#include "palette.glsl"

void main()
{
    // UV текущего пикселя в окне (0..1) — так раскладка не зависит от разрешения окна.
    vec2 uv = gl_FragCoord.xy / uWindowRes;
    // Ячейка (в координатах источника) и позиция внутри неё.
    vec2 cellCount = uResolution / uCellSize;
    vec2 cell = floor(uv * cellCount);
    vec2 local = fract(uv * cellCount);

    // Средняя яркость ячейки: мип-уровень, где ячейка занимает ~ один тексель.
    // LOD на единицу меньше «идеального»: так края объекта не размываются в фон.
    float lod = max(log2(uCellSize) - 1.0, 0.0);
    vec2 cellCenterUv = (cell + 0.5) / cellCount;
    vec3 avg = textureLod(uScene, cellCenterUv, lod).rgb;

    // Края силуэта: ячейка частично закрыта фоном, и среднее «съедало» контур.
    // Берём максимум по четырём точкам внутри ячейки — символ остаётся на месте,
    // пока объект занимает хоть часть клетки.
    vec2 off = 0.25 / cellCount;
    vec3 q1 = textureLod(uScene, cellCenterUv + vec2(-off.x, -off.y), lod).rgb;
    vec3 q2 = textureLod(uScene, cellCenterUv + vec2( off.x, -off.y), lod).rgb;
    vec3 q3 = textureLod(uScene, cellCenterUv + vec2(-off.x,  off.y), lod).rgb;
    vec3 q4 = textureLod(uScene, cellCenterUv + vec2( off.x,  off.y), lod).rgb;
    avg = max(avg, max(max(q1, q2), max(q3, q4)));

    float lum = dot(avg, vec3(0.299, 0.587, 0.114));

    // Пустота (очень тёмный фон) — без символа, просто чёрный.
    // Порог низкий: у краёв объекта ячейка частично закрыта фоном, и её средняя
    // яркость мала — с высоким порогом силуэт «выедался» по краям.
    if (lum < 0.015) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Гамма-коррекция яркости: осветляет затемнённые участки, грани становятся видны.
    float lumBright = pow(min(lum, 1.0), 0.7);
    int idx = int(clamp(lumBright, 0.0, 0.9999) * GLYPH_COUNT);

    // Глиф из атласа; alpha — маска символа.
    // Небольшой отступ от границ ячейки атласа: билинейная фильтрация не должна
    // захватывать соседний символ (иначе глифы «накладываются» друг на друга).
    vec2 localClamped = clamp(local, uGlyphInset, 1.0 - uGlyphInset);
    vec2 glyphUv = vec2((float(idx) + localClamped.x) / GLYPH_COUNT, localClamped.y);
    float glyph = texture(uGlyphs, glyphUv).a;

    vec3 color = applyPalette(avg, uPaletteIndex);
    // Фона нет (эстетика ASCII), поэтому штрих делаем максимально ярким:
    // усиление маски «утолщает» сглаженные края символа.
    float mask = clamp(glyph * uGlyphGain, 0.0, 1.0);
    FragColor = vec4(color * mask * uExposure, 1.0);
}
