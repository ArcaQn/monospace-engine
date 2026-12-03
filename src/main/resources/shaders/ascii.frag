#version 460 core

out vec4 FragColor;

uniform sampler2D uScene;   // текстура сцены (FBO или результат трассировки)
uniform sampler2D uGlyphs;  // атлас символов . : - = + * # % @
uniform vec2 uResolution;   // разрешение текстуры-источника в пикселях
uniform vec2 uWindowRes;    // разрешение окна в пикселях
uniform float uCellSize;    // размер ячейки в пикселях источника
uniform float uGlyphCount;  // сколько символов в атласе (не константа: их число меняется)
uniform int uPaletteIndex;
// Компенсация яркости: глиф занимает лишь часть ячейки, поэтому без усиления
// ASCII-картинка выглядит заметно темнее полигональной.
uniform float uGlyphGain;   // усиление маски символа
uniform float uBackground;  // подсветка подложки ячейки (0 — чистый чёрный фон)
uniform float uExposure;    // общая яркость после композиции

#include "palette.glsl"

void main()
{
    // Сетка строится по разрешению ОКНА, а не текстуры: иначе при несовпадении
    // размеров и дробном числе ячеек верхний ряд символов получался обрезанным.
    // Число ячеек целое, поэтому размер клетки может чуть отличаться от заданного.
    vec2 cellCount = max(floor(uWindowRes / uCellSize), vec2(1.0));
    vec2 cellPx = uWindowRes / cellCount;

    vec2 cell = floor(gl_FragCoord.xy / cellPx);
    vec2 local = fract(gl_FragCoord.xy / cellPx);

    // Средняя яркость ячейки: мип-уровень, где ячейка занимает ~ один тексель.
    // LOD на единицу меньше «идеального»: так края объекта не размываются в фон.
    float lod = max(log2(cellPx.x) - 1.0, 0.0);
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

    // Пустота (чёрный фон) — без символа. Фон очищается строго в чёрный,
    // поэтому любой заметный цвет в ячейке означает объект.
    if (lum < 0.015) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Гамма-коррекция яркости: осветляет затемнённые участки, грани становятся видны.
    float lumBright = pow(min(lum, 1.0), 0.7);
    int idx = int(clamp(lumBright, 0.0, 0.9999) * uGlyphCount);

    // Глиф из атласа; alpha — маска символа.
    // Мип-уровень выбираем явно и ограничиваем сверху: глубокие уровни усредняют
    // соседние ячейки атласа, из-за чего символы «протекали» и обрезались.
    float glyphLod = clamp(log2(128.0 / max(cellPx.x, 1.0)), 0.0, 2.0);
    vec2 glyphUv = vec2((float(idx) + local.x) / uGlyphCount, local.y);
    float glyph = textureLod(uGlyphs, glyphUv, glyphLod).a;

    vec3 color = applyPalette(avg, uPaletteIndex);
    // Фона нет (эстетика ASCII), поэтому штрих делаем максимально ярким:
    // усиление маски «утолщает» сглаженные края символа.
    float mask = clamp(glyph * uGlyphGain, 0.0, 1.0);
    FragColor = vec4(color * mask * uExposure, 1.0);
}
