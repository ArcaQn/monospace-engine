#version 460 core

in vec2 vTexCoord;
in vec3 vNormal;

out vec4 FragColor;

uniform sampler2D uTexture;
uniform int uHasTexture;      // 1 — есть текстура, 0 — сплошной цвет
uniform vec3 uColor;          // базовый цвет, когда текстуры нет
uniform vec3 uEmissive;       // цвет излучения объекта
uniform float uEmissiveIntensity;

void main()
{
    // База: текстура, если назначена, иначе сплошной цвет материала.
    vec3 base = uHasTexture == 1 ? texture(uTexture, vTexCoord).rgb : uColor;
    // Излучение добавляется сверху: светящиеся объекты видны независимо от освещения.
    // Полное освещение (ambient/diffuse/specular) появится на следующем этапе.
    vec3 color = base + uEmissive * uEmissiveIntensity;
    FragColor = vec4(color, 1.0);
}
