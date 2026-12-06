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
// Затухание удалённых объектов: глубина сцены + параметры эффекта из конфига.
uniform sampler2D uDepth;
uniform vec2 uNearFar;      // near и far камеры
uniform int uFadeEnabled;
uniform float uFadeStart;
uniform float uFadeEnd;
uniform float uFadeIntensity;

#include "palette.glsl"

const vec3 LUMA = vec3(0.299, 0.587, 0.114);

// Глубина из буфера в метрах вдоль оси взгляда. Большое число означает «фон».
float linearDepth(vec2 uv) {
    float d = textureLod(uDepth, uv, 0.0).r;
    if (d >= 0.999999) {
        return 1.0e9;
    }
    // Перспективная проекция: обратное преобразование NDC-глубины в z камеры.
    float z = d * 2.0 - 1.0;
    return (2.0 * uNearFar.x * uNearFar.y) / (uNearFar.y + uNearFar.x - z * (uNearFar.y - uNearFar.x));
}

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
    vec3 center = textureLod(uScene, cellCenterUv, lod).rgb;

    // Дополнительные точки внутри ячейки — для сохранения силуэта на краях.
    vec2 off = 0.25 / cellCount;
    vec3 q1 = textureLod(uScene, cellCenterUv + vec2(-off.x, -off.y), lod).rgb;
    vec3 q2 = textureLod(uScene, cellCenterUv + vec2( off.x, -off.y), lod).rgb;
    vec3 q3 = textureLod(uScene, cellCenterUv + vec2(-off.x,  off.y), lod).rgb;
    vec3 q4 = textureLod(uScene, cellCenterUv + vec2( off.x,  off.y), lod).rgb;

    // Самая яркая из пяти точек нужна только для проверки «есть ли тут объект»:
    // так край силуэта не «выедается» фоном.
    float bestLum = dot(center, LUMA);
    vec3 candidates[4] = vec3[4](q1, q2, q3, q4);
    for (int i = 0; i < 4; i++) {
        bestLum = max(bestLum, dot(candidates[i], LUMA));
    }

    // Для самого символа и его цвета берём центральную точку — она честно
    // описывает эту ячейку, поэтому грани остаются различимыми.
    float lum = dot(center, LUMA);

    // Пустота (чёрный фон) — без символа. Проверяем по самой яркой точке ячейки:
    // так край силуэта не «выедается» фоном.
    if (bestLum < 0.015) {
        FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Гамма-коррекция: слегка осветляет тени, но оставляет заметную разницу
    // между гранями (при 0.7 весь диапазон сжимался к плотным символам).
    float lumBright = pow(min(lum, 1.0), 0.85);
    int idx = int(clamp(lumBright, 0.0, 0.9999) * uGlyphCount);

    // Глиф из атласа; alpha — маска символа.
    // Мип-уровень выбираем явно и ограничиваем сверху: глубокие уровни усредняют
    // соседние ячейки атласа, из-за чего символы «протекали» и обрезались.
    float glyphLod = clamp(log2(128.0 / max(cellPx.x, 1.0)), 0.0, 2.0);
    vec2 glyphUv = vec2((float(idx) + local.x) / uGlyphCount, local.y);
    float glyph = textureLod(uGlyphs, glyphUv, glyphLod).a;

    vec3 color = applyPalette(center, uPaletteIndex);
    // Фона нет (эстетика ASCII), поэтому штрих делаем максимально ярким:
    // усиление маски «утолщает» сглаженные края символа.
    float mask = clamp(glyph * uGlyphGain, 0.0, 1.0);

    // Затухание по расстоянию до камеры: далёкие объекты бледнеют и пропадают.
    // Работает только в ASCII-режиме и только при включённом эффекте.
    float fade = 1.0;
    if (uFadeEnabled == 1 && uFadeIntensity > 0.0) {
        // Минимум по пяти точкам: на краю силуэта центр ячейки может попасть
        // в фон, тогда как часть клетки ещё занята объектом.
        float dist = linearDepth(cellCenterUv);
        dist = min(dist, linearDepth(cellCenterUv + vec2(-off.x, -off.y)));
        dist = min(dist, linearDepth(cellCenterUv + vec2( off.x, -off.y)));
        dist = min(dist, linearDepth(cellCenterUv + vec2(-off.x,  off.y)));
        dist = min(dist, linearDepth(cellCenterUv + vec2( off.x,  off.y)));

        if (dist < 1.0e8) {
            float t = clamp((dist - uFadeStart) / max(uFadeEnd - uFadeStart, 1.0e-4), 0.0, 1.0);
            fade = mix(1.0, 1.0 - t, uFadeIntensity);
        }
    }

    FragColor = vec4(color * mask * uExposure * fade, 1.0);
}
