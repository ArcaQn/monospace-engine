#version 460 core

in vec3 vWorldPos;
in vec2 vTexCoord;
in vec4 vLightSpacePos;

out vec4 FragColor;

uniform sampler2D uTexture;
uniform int uHasTexture;
uniform vec3 uColor;
uniform vec3 uSpecular;
uniform float uShininess;
uniform vec3 uEmissive;
uniform float uEmissiveIntensity;

// Освещение
uniform vec3 uAmbient;
uniform vec3 uCameraPos;
uniform int uLightCount;
#define MAX_LIGHTS 8
uniform vec3 uLightPositions[MAX_LIGHTS];
uniform vec3 uLightColors[MAX_LIGHTS];
uniform float uLightIntensities[MAX_LIGHTS];

// Направленный свет с картой теней
uniform int uShadowEnabled;
uniform vec3 uSunDirection;   // куда светит солнце
uniform vec3 uSunColor;
uniform float uSunIntensity;
uniform sampler2D uShadowMap;

uniform int uPaletteIndex;

// Затемнение объекта: 1 — обычная яркость, 0 — полностью тёмный.
// Используется для плавного появления чанков при загрузке.
uniform float uTint;
// Смешивание с белым: появление чанка из тумана.
uniform float uWhiten;

#include "palette.glsl"

// Мягкая тень: PCF 3x3 — 9 выборок из карты глубины, дают сглаженный край.
float sunShadow(vec3 N) {
    if (uShadowEnabled == 0) {
        return 1.0;
    }
    vec3 proj = vLightSpacePos.xyz / vLightSpacePos.w;
    proj = proj * 0.5 + 0.5;            // NDC [-1..1] -> UV [0..1]
    if (proj.z > 1.0) {
        return 1.0;                      // за дальней плоскостью света тени нет
    }

    vec3 L = normalize(-uSunDirection);
    // Смещение по нормали: поверхности под углом к свету сильнее страдают от акне.
    float bias = max(0.0035 * (1.0 - dot(N, L)), 0.0007);

    vec2 texel = 1.0 / vec2(textureSize(uShadowMap, 0));
    float shadow = 0.0;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            float depth = texture(uShadowMap, proj.xy + vec2(x, y) * texel).r;
            shadow += (proj.z - bias > depth) ? 0.0 : 1.0;
        }
    }
    return shadow / 9.0;
}

void main()
{
    vec3 base = uHasTexture == 1 ? texture(uTexture, vTexCoord).rgb : uColor;
    vec3 V = normalize(uCameraPos - vWorldPos);

    // Плоская закраска: нормаль грани из производных мировой позиции по экрану.
    // Каждый полигон освещён целиком — грани видны чётко, без сглаживания.
    vec3 N = normalize(cross(dFdx(vWorldPos), dFdy(vWorldPos)));
    if (dot(N, V) < 0.0) {
        N = -N; // ориентируем наружу (к камере)
    }

    // Фоновое освещение.
    vec3 result = uAmbient * base;

    // Направленный свет (солнце) — единственный источник теней.
    vec3 L = normalize(-uSunDirection);
    float sunDiff = max(dot(N, L), 0.0);
    vec3 sunH = normalize(L + V);
    float sunSpec = pow(max(dot(N, sunH), 0.0), max(uShininess, 1.0));
    float shadow = sunShadow(N);
    vec3 sunTerm = uSunColor * uSunIntensity * shadow;
    result += base * sunDiff * sunTerm;
    result += uSpecular * sunSpec * sunTerm;

    // Точечные источники (без теней): заполняющий свет сцены.
    for (int i = 0; i < uLightCount && i < MAX_LIGHTS; i++) {
        vec3 toLight = uLightPositions[i] - vWorldPos;
        float dist = length(toLight);
        vec3 pointL = toLight / dist;
        float diff = max(dot(N, pointL), 0.0);

        vec3 H = normalize(pointL + V);
        // max(shininess,1) защищает от pow(0,0)=NaN (glTF часто отдаёт shininess=0).
        float spec = pow(max(dot(N, H), 0.0), max(uShininess, 1.0));

        // Затухание по расстоянию: точечный источник должен слабеть с дистанцией.
        float attenuation = 1.0 / (1.0 + 0.08 * dist * dist);
        vec3 lightColor = uLightColors[i] * uLightIntensities[i] * attenuation;
        result += base * diff * lightColor;
        result += uSpecular * spec * lightColor;
    }

    // Излучение объекта добавляется независимо от освещения.
    result += uEmissive * uEmissiveIntensity;

    vec3 shaded = applyPalette(result, uPaletteIndex) * uTint;
    FragColor = vec4(mix(shaded, vec3(1.0), uWhiten), 1.0);
}
