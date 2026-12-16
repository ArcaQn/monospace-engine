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
uniform float uExposure;    // общая яркость после композиции
// Градиентная подложка: цвет неба в пустых областях и затемнение цвета
// объектов под символами.
uniform int uBackgroundEnabled;
uniform vec3 uSkyColor;
uniform float uBackgroundDark;
// Затухание удалённых объектов: глубина сцены + параметры эффекта из конфига.
uniform sampler2D uDepth;
uniform vec2 uNearFar;      // near и far камеры
uniform int uFadeEnabled;
uniform float uFadeStart;
uniform float uFadeEnd;
uniform float uFadeIntensity;

// --- Туман ---
// Белая дымка: далёкие объекты и границы вертикальной секции растворяются в ней.
uniform int uFogEnabled;
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uFogVertical;
uniform mat4 uInvViewProj;   // обратная матрица вида-проекции: глубина -> мир
uniform float uCameraY;     // высота камеры: нужна для градиента неба
uniform float uSectionTop;   // мировая Y верхней границы сектора
uniform float uSectionBottom;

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

// Мировая позиция по экранной координате и глубине: нужна для вертикального тумана.
vec3 worldFromDepth(vec2 uv) {
    float d = textureLod(uDepth, uv, 0.0).r;
    vec4 ndc = vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
    vec4 world = uInvViewProj * ndc;
    return world.xyz / max(world.w, 1.0e-6);
}

// Доля тумана: расстояние до камеры плюс близость к границам сектора по высоте.
float fogAmount(vec3 world, float distance) {
    if (uFogEnabled != 1) {
        return 0.0;
    }
    float horizontal = smoothstep(uFogStart, uFogEnd, distance);
    float nearTop = smoothstep(uSectionTop - uFogVertical, uSectionTop, world.y);
    float nearBottom = 1.0 - smoothstep(uSectionBottom, uSectionBottom + uFogVertical, world.y);
    return clamp(max(horizontal, max(nearTop, nearBottom)), 0.0, 1.0);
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

    // Для самого символа и его цвета берём центральную точку — она честно
    // описывает эту ячейку, поэтому грани остаются различимыми.
    float lum = dot(center, LUMA);

    // «Есть ли в ячейке объект» определяем по глубине, а не по яркости:
    // небо теперь голубое, и по яркости оно неотличимо от светлого объекта.
    // Минимум по пяти точкам не даёт «съесть» край силуэта.
    float dist = linearDepth(cellCenterUv);
    dist = min(dist, linearDepth(cellCenterUv + vec2(-off.x, -off.y)));
    dist = min(dist, linearDepth(cellCenterUv + vec2( off.x, -off.y)));
    dist = min(dist, linearDepth(cellCenterUv + vec2(-off.x,  off.y)));
    dist = min(dist, linearDepth(cellCenterUv + vec2( off.x,  off.y)));

    // Все точки на дальней плоскости — пустая ячейка: ровное небо без символа.
    if (dist >= 1.0e8) {
        // Небо: у горизонта белеет от тумана, выше остаётся голубым.
        // Высоту луча берём по дальней точке, восстановленной из глубины.
        vec3 sky = uBackgroundEnabled == 1 ? uSkyColor : vec3(0.0);
        if (uFogEnabled == 1) {
            float elevation = worldFromDepth(cellCenterUv).y - uCameraY;
            float skyFog = 1.0 - smoothstep(0.0, max(uNearFar.y * 0.18, 1.0), elevation);
            sky = mix(sky, uFogColor, skyFog);
        }
        FragColor = vec4(sky, 1.0);
        return;
    }

    // --- Затухание по расстоянию ---
    // Считаем до подложки: далёкий объект гаснет целиком, поэтому его подложка
    // тоже уходит к небу и на горизонте не появляется тёмная полоса.
    float fade = 1.0;
    if (uFadeEnabled == 1 && uFadeIntensity > 0.0) {
        float t = clamp((dist - uFadeStart) / max(uFadeEnd - uFadeStart, 1.0e-4), 0.0, 1.0);
        // S-кривая вместо линейной: у начала гашение нарастает мягко,
        // поэтому горизонт не выглядит полосой с резким краем.
        t = t * t * (3.0 - 2.0 * t);
        fade = mix(1.0, 1.0 - t, uFadeIntensity);
    }

    // --- Подложка под символом ---
    // Считаем по фрагменту, а не по центру ячейки: иначе переход к небу шёл бы
    // ступеньками размером в символ. «Сколько здесь объекта» берём из альфы:
    // сцена очищена прозрачным фоном, объекты пишут альфу 1, поэтому после
    // размытия получается мягкая маска силуэта — короткий плавный край.
    vec2 screenUv = gl_FragCoord.xy / uWindowRes;
    float bgLod = max(log2(cellPx.x), 1.0);
    vec4 soft = textureLod(uScene, screenUv, bgLod);
    float coverage = soft.a;

    vec3 background = vec3(0.0);
    if (uBackgroundEnabled == 1) {
        // Затемнённый цвет объекта: символ поверх него остаётся читаемым.
        // Цвет неба не подмешивается в сам объект — иначе тени отдают синим.
        vec3 objectBackground = applyPalette(soft.rgb, uPaletteIndex) * uBackgroundDark;
        background = mix(uSkyColor, objectBackground, coverage);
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

    // Туман смешивает готовую ячейку с белым: символы вдали и у границ секции
    // растворяются, поэтому переход получается плавным. Считаем по фрагменту,
    // а не по центру ячейки, иначе край тумана шёл бы ступеньками.
    vec3 composed = background + color * mask * uExposure * fade;
    vec3 world = worldFromDepth(screenUv);
    float fogDistance = linearDepth(screenUv);
    if (fogDistance >= 1.0e8) {
        // Фрагмент ячейки попал в небо рядом с силуэтом. Если считать туман по
        // его глубине, получается белая обводка вокруг объекта — берём данные
        // ячейки, то есть сам объект.
        fogDistance = dist;
        world = worldFromDepth(cellCenterUv);
    }
    FragColor = vec4(mix(composed, uFogColor, fogAmount(world, fogDistance)), 1.0);
}
