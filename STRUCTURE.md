# Структура проекта

Код разделён по пакетам согласно ответственности. Точка входа — `monospace.Main`.

```
src/main/java/monospace/
├── Main.java                  точка входа, запускает окно
├── app/
│   ├── Window.java            окно, контекст OpenGL, ввод, главный цикл, скриншот
│   └── DemoScene.java         сборка демо-сцены: модели, пол, светящийся куб, свет
├── config/
│   └── EngineConfig.java      единая конфигурация с проверкой значений
├── camera/
│   └── Camera.java            камера: облёт (ORBIT) и полёт (FIRST_PERSON)
├── scene/
│   ├── Scene.java             корневые объекты, источники света, ambient
│   ├── GameObject.java        объект: трансформация + сетка + материал, иерархия
│   ├── Transform.java         позиция, поворот, масштаб; мировые матрицы
│   ├── Light.java             точечный источник света
│   └── DirectionalLight.java  направленный свет («солнце»), источник теней
├── gfx/                       низкоуровневые ресурсы GPU
│   ├── Shader.java            программа GLSL + загрузка ресурсов + #include
│   ├── Texture.java           текстура из памяти/RGBA
│   ├── Framebuffer.java       FBO для ASCII-прохода (цвет + глубина)
│   ├── Mesh.java              VAO/VBO, отрисовка, мировые границы
│   ├── MeshData.java          данные сетки на CPU
│   └── Material.java          цвет/текстура, блик, излучение
├── render/                    проходы рендеринга
│   ├── Renderer.java          теневой проход, полигональный и ASCII-вывод
│   ├── ShadowMap.java         карта теней для направленного света
│   └── GlyphAtlas.java        атлас символов для ASCII-режима
└── model/
    ├── Model.java             результат загрузки: сетки + материалы
    └── ModelLoader.java       импорт через Assimp (GLB и другие форматы)

src/main/resources/
├── config/engine.properties   значения по умолчанию для всей конфигурации
└── shaders/                   GLSL: lit, shadow, ascii, fullscreen, palette.glsl
```

## Поток кадра

```
Window.loop()
  → Camera.update(deltaTime, ...)        движение камеры
  → Renderer.render(scene, camera)
        → ShadowMap.render()             глубина со стороны солнца
        → Renderer.renderScene()         все объекты с освещением
        → Renderer.renderAsciiPass()     символы (если ASCII включён)
  → glfwSwapBuffers()
```

## Конфигурация

Все настройки собраны в `src/main/resources/config/engine.properties`.
Приоритет значений:

1. системное свойство `-Dmonospace.<ключ>=...`;
2. файл `engine.properties`;
3. значение по умолчанию в `EngineConfig`.

Недопустимые значения заменяются на допустимые, в консоль пишется предупреждение.

Основные группы: `window.*`, `render.*`, `ascii.*`, `lighting.*`, `debug.*`.

| Ключ | По умолчанию | Смысл |
|---|---|---|
| `camera.firstPerson` | `true` | старт в режиме от первого лица (F1 переключает) |

Затухание удалённых объектов в ASCII-режиме управляется ключами:

| Ключ | По умолчанию | Смысл |
|---|---|---|
| `ascii.fadeEnabled` | `true` | включить эффект |
| `ascii.fadeStart` | `3.5` | расстояние, где начинается гашение |
| `ascii.fadeEnd` | `14.0` | расстояние, где символ гаснет полностью |
| `ascii.fadeIntensity` | `0.85` | сила эффекта: 0 — выключен, 1 — полный |

Затухание использует буфер глубины FBO: расстояние берётся по оси взгляда и
переводится из NDC-глубины через near/far камеры. На полигональный режим не влияет.

Примеры:

```powershell
# оконный режим без теней на маленьком разрешении
.\gradlew.bat run "-Dmonospace.window.fullscreen=false" "-Dmonospace.window.width=1280" "-Dmonospace.render.shadows=false"

# крупные символы, моделей нет, кадр сохраняется в файл
.\gradlew.bat run "-Dmonospace.ascii.cellSize=40" "-Dmonospace.debug.modelsDir=models" "-Dmonospace.debug.screenshot=shot.png"
```

Старые короткие флаги (`-Dmonospace.smoke`, `-Dmonospace.ascii`, `-Dmonospace.cell`,
`-Dmonospace.shadows`, `-Dmonospace.screenshot`, `-Dmonospace.models`,
`-Dmonospace.atlas`, `-Dmonospace.font`) поддерживаются как синонимы.

## Управление

| Клавиша | Действие |
|---|---|
| ЛКМ + мышь | облёт камеры (режим ORBIT) |
| колесо | приближение/удаление |
| F1 | режим камеры: облёт ↔ полёт |
| F2 | ASCII ↔ полигональный режим |
| F3 | затухание далёких символов (ASCII) вкл/выкл |
| F4 | палитра: выкл → ч/б → сепия → холодная → люминофор |
| F11 | полный экран |
| Z / X | размер символа ASCII (мельче/крупнее) |
| W/A/S/D, Q/E, Space/Shift | движение камеры |
| Esc | выход |
