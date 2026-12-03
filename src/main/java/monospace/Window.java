package monospace;

import org.joml.Vector3f;
import org.lwjgl.*;
import org.lwjgl.glfw.*;
import org.lwjgl.opengl.*;
import org.lwjgl.system.*;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import static org.lwjgl.glfw.Callbacks.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryStack.*;
import static org.lwjgl.system.MemoryUtil.*;

public class Window {

    // Дескриптор («номерок») окна
    private long window;

    // Сцена со всеми объектами
    private Scene scene;

    // Шейдерная программа
    private Shader shader;

    // Орбитальная камера вокруг центра мира (0, 0, 0)
    private Camera camera;

    // Состояние перетаскивания мышью: вращаем камеру только с зажатой ЛКМ
    private boolean dragging;
    private double lastMouseX;
    private double lastMouseY;

    // Состояние клавиш: true — зажата. Индекс — код клавиши GLFW.
    private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];

    // Режим проверки: с -Dmonospace.smoke=true окно закрывается само через ~120 кадров,
    // чтобы запуск по таймауту не зависал навсегда. Не меняет поведение без этого параметра.
    private final boolean smokeTest = Boolean.getBoolean("monospace.smoke");

    // Отладочный скриншот: с -Dmonospace.screenshot=путь.png сохраняется кадр (для диагностики).
    private final String screenshotPath = System.getProperty("monospace.screenshot");

    // Зазор между моделями в ряду (в мировых единицах).
    private static final float MODEL_GAP = 2.0f;

    // Полноэкранный режим: стартуем в fullscreen, F11 переключает.
    private boolean fullscreen = true;
    private int windowedX = 100, windowedY = 100, windowedWidth = 1600, windowedHeight = 900;

    // Текущая палитра (0 — выключена), F4 циклически: выкл -> ... -> выкл.
    private int paletteIndex = 0;
    private static final int PALETTE_COUNT = 5;

    // Максимум точечных источников, передаваемых в шейдер.
    private static final int MAX_LIGHTS = 8;

    // Вспомогательный вектор, чтобы не выделять память в каждом кадре.
    private final Vector3f lightPosition = new Vector3f();

    // Режимы отображения: ASCII — основной, полигональный — служебный (F2).
    private boolean asciiMode = Boolean.parseBoolean(System.getProperty("monospace.ascii", "true"));
    // Тени включены по умолчанию; F3 переключает для наглядного сравнения.
    private boolean shadowsEnabled = Boolean.parseBoolean(System.getProperty("monospace.shadows", "true"));
    // Размер ячейки ASCII в пикселях: Z уменьшает, X увеличивает (с ограничением).
    // Начальное значение можно переопределить -Dmonospace.cell=... (для проверки).
    private int cellSize = Integer.getInteger("monospace.cell", 16);
    private static final int MIN_CELL = 4;
    private static final int MAX_CELL = 64;

    // Яркость ASCII подбирается под полигональный режим: символ покрывает не всю
    // ячейку, поэтому маску усиливаем и добавляем лёгкую подложку.
    private static final float GLYPH_GAIN = 1.25f;
    private static final float GLYPH_BACKGROUND = 0.0f;
    private static final float ASCII_EXPOSURE = 1.9f;

    // FBO для рендера сцены в ASCII-режиме и его размер.
    private Framebuffer framebuffer;
    private int framebufferWidth = 1600;
    private int framebufferHeight = 900;

    // ASCII-проход.
    private Shader asciiShader;
    private GlyphAtlas glyphAtlas;
    private int fullscreenVao;

    // Тени: карта глубины со стороны солнца.
    private ShadowMap shadowMap;
    private Shader shadowShader;

    // Список объектов, собираемый один раз за кадр (для теневого прохода и рендера).
    private final List<GameObject> renderList = new ArrayList<>();

    public void run() throws IOException {
        System.out.println("Hello LWJGL " + Version.getVersion() + "!");

        init();
        loop();
        cleanup();
    }

    private void init() throws IOException {
        GLFWErrorCallback.createPrint(System.err).set();

        if ( !glfwInit() )
            throw new IllegalStateException("Unable to initialize GLFW");

        // Настроить GLFW
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 6);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);

        window = glfwCreateWindow(1600, 900, "Monospace", NULL, NULL);
        if ( window == NULL )
            throw new RuntimeException("Failed to create the GLFW window");

        glfwSetKeyCallback(
                window, (win, key, scancode, action, mods) -> {
                    if ( key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE )
                        glfwSetWindowShouldClose(win, true);

                    // F1 — однократное событие: повтор (GLFW_REPEAT) режим не переключает.
                    if ( key == GLFW_KEY_F1 && action == GLFW_PRESS ) {
                        camera.toggleMode();
                        applyCursorMode();
                    }

                    // F11 — полноэкранный/оконный режим.
                    if ( key == GLFW_KEY_F11 && action == GLFW_PRESS )
                        toggleFullscreen();

                    // F4 — циклическое переключение палитры.
                    if ( key == GLFW_KEY_F4 && action == GLFW_PRESS )
                        paletteIndex = (paletteIndex + 1) % PALETTE_COUNT;

                    // F2 — переключение ASCII / полигональный режим.
                    if ( key == GLFW_KEY_F2 && action == GLFW_PRESS )
                        asciiMode = !asciiMode;

                    // Z/X — размер ячейки ASCII (меньше/больше), с ограничением.
                    if ( (key == GLFW_KEY_Z) && (action == GLFW_PRESS || action == GLFW_REPEAT) )
                        cellSize = Math.max(MIN_CELL, cellSize - 1);
                    if ( (key == GLFW_KEY_X) && (action == GLFW_PRESS || action == GLFW_REPEAT) )
                        cellSize = Math.min(MAX_CELL, cellSize + 1);

                    // F3 — вкл/выкл тени (для сравнения сцены с тенями и без).
                    if ( key == GLFW_KEY_F3 && action == GLFW_PRESS )
                        shadowsEnabled = !shadowsEnabled;

                    // Остальные клавиши храним как состояние: движение считается
                    // в каждом кадре с учётом deltaTime.
                    if ( key < 0 || key > GLFW_KEY_LAST )
                        return;

                    if ( action == GLFW_PRESS )
                        keys[key] = true;
                    else if ( action == GLFW_RELEASE )
                        keys[key] = false;
                });

        // Стартуем сразу в полном экране (F11 вернёт в окно).
        GLFWVidMode vidmode = glfwGetVideoMode(glfwGetPrimaryMonitor());
        if (vidmode != null) {
            glfwSetWindowMonitor(window, glfwGetPrimaryMonitor(), 0, 0,
                    vidmode.width(), vidmode.height(), GLFW_DONT_CARE);
        }

        // Сделать контекст OpenGL текущим
        glfwMakeContextCurrent(window);
        // Загрузить функции OpenGL (сразу после контекста)
        GL.createCapabilities();
        // Включить вертикальную синхронизацию
        glfwSwapInterval(1);
        // Тест глубины: ближние объекты перекрывают дальние
        glEnable(GL_DEPTH_TEST);

        // Камера создаётся после контекста, но до первого кадра
        camera = new Camera();

        // При изменении размера окна обновлять область рисования и пропорции камеры.
        // Берём framebuffer, а не размер окна: при масштабировании DPI они различаются.
        glfwSetFramebufferSizeCallback(window, (win, width, height) -> {
            glViewport(0, 0, width, height);
            camera.setAspect(width, height);
            framebufferWidth = width;
            framebufferHeight = height;
            if (framebuffer != null) {
                framebuffer.resize(width, height);
            }
        });

        // ЛКМ зажата — вращаем камеру, отпущена — перестаём
        glfwSetMouseButtonCallback(window, (win, button, action, mods) -> {
            if ( button != GLFW_MOUSE_BUTTON_LEFT )
                return;

            if ( action == GLFW_PRESS ) {
                dragging = true;
                // Запоминаем точку, от которой будем считать смещение мыши
                try ( MemoryStack stack = stackPush() ) {
                    DoubleBuffer pX = stack.mallocDouble(1);
                    DoubleBuffer pY = stack.mallocDouble(1);
                    glfwGetCursorPos(win, pX, pY);
                    lastMouseX = pX.get(0);
                    lastMouseY = pY.get(0);
                }
            } else if ( action == GLFW_RELEASE ) {
                dragging = false;
            }
        });

        // Движение мыши: в полёте — обзор, в редакторе — облёт с зажатой ЛКМ
        glfwSetCursorPosCallback(window, (win, xPos, yPos) -> {
            if ( camera.mode() == Camera.Mode.FIRST_PERSON ) {
                // Курсор в этом режиме захвачен, кнопку держать не нужно.
                camera.look(xPos - lastMouseX, yPos - lastMouseY);
                lastMouseX = xPos;
                lastMouseY = yPos;
                return;
            }

            if ( !dragging )
                return;

            camera.orbit(xPos - lastMouseX, yPos - lastMouseY);
            lastMouseX = xPos;
            lastMouseY = yPos;
        });

        // Колесо мыши приближает и отдаляет камеру
        glfwSetScrollCallback(window, (win, xOffset, yOffset) -> camera.zoom(yOffset));

        // Начальный viewport и aspect: без этого драйвер сам решает, куда рисовать,
        // и картинка при старте может быть растянута.
        try ( MemoryStack stack = stackPush() ) {
            IntBuffer fbWidth = stack.mallocInt(1);
            IntBuffer fbHeight = stack.mallocInt(1);
            glfwGetFramebufferSize(window, fbWidth, fbHeight);

            framebufferWidth = fbWidth.get(0);
            framebufferHeight = fbHeight.get(0);
            glViewport(0, 0, framebufferWidth, framebufferHeight);
            camera.setAspect(framebufferWidth, framebufferHeight);
        }

        glfwShowWindow(window);

        shader = Shader.load("/shaders/lit.vert", "/shaders/lit.frag");

        System.out.println("OpenGL: " + glGetString(GL_VERSION));
        System.out.println("Видеокарта: " + glGetString(GL_RENDERER));

        scene = new Scene();
        buildScene();

        // ASCII-инфраструктура: FBO, атлас символов, шейдер и пустой VAO для полноэкранного треугольника.
        framebuffer = new Framebuffer(framebufferWidth, framebufferHeight);
        glyphAtlas = new GlyphAtlas();
        asciiShader = Shader.load("/shaders/fullscreen.vert", "/shaders/ascii.frag");
        fullscreenVao = GL30.glGenVertexArrays();

        // Тени: шейдер глубины и карта теней.
        shadowShader = Shader.load("/shaders/shadow.vert", "/shaders/shadow.frag");
        shadowMap = new ShadowMap();
    }

    // Собирает сцену: подхватывает все модели из папки models/ и раскладывает их
    // в ряд, плюс светящийся объект для демонстрации излучения.
    private void buildScene() {
        // Окружение: ambient + две лампы СПЕРЕДИ (со стороны камеры), чтобы видимая
        // часть модели была освещена равномерно, а не «справа ярко, слева чёрное».
        scene.setAmbient(0.25f, 0.25f, 0.30f);
        scene.add(new Light(4.0f, 5.0f, 5.0f, 1.0f, 0.98f, 0.95f, 3.0f));  // тёплый спереди-справа
        scene.add(new Light(-4.0f, 3.0f, 5.0f, 0.6f, 0.65f, 1.0f, 1.5f));  // холодный спереди-слева

        List<LoadedModel> models = loadAllModels(findModelFiles());

        if (models.isEmpty()) {
            // Моделей нет или ни одна не загрузилась — показываем процедурный куб,
            // чтобы программа работала и без внешних файлов.
            GameObject cube = new GameObject("cube");
            cube.setMesh(new Mesh(cubeMeshData()));
            cube.setMaterial(new Material().setTexture(checkerTexture()));
            scene.add(cube);
        } else {
            layoutModels(models);
        }

        // Светящийся объект над центром: демонстрация того, что любой объект
        // может быть источником света (цвет + яркость).
        GameObject emissive = new GameObject("emissive");
        emissive.setMesh(new Mesh(cubeMeshData()));
        emissive.setMaterial(new Material()
                .setColor(1.0f, 0.2f, 0.2f)
                .setEmissive(1.0f, 0.1f, 0.05f, 0.5f));
        emissive.transform().setPosition(0.0f, 2.5f, 0.0f).setScale(0.4f, 0.4f, 0.4f);
        scene.add(emissive);

        // Пол: большая горизонтальная плоскость, на которой видны падающие тени.
        GameObject ground = new GameObject("ground");
        ground.setMesh(new Mesh(groundMeshData(24.0f)));
        ground.setMaterial(new Material()
                .setColor(0.55f, 0.55f, 0.6f)
                .setTexture(checkerTexture())
                .setShininess(8.0f));
        ground.transform().setPosition(0.0f, -1.05f, 0.0f);
        scene.add(ground);
    }

    // Плоскость на полу (2 треугольника) с UV, растянутыми по размеру в мировых единицах.
    private MeshData groundMeshData(float halfSize) {
        float[] positions = {
                -halfSize, 0.0f, -halfSize,
                 halfSize, 0.0f, -halfSize,
                 halfSize, 0.0f,  halfSize,
                -halfSize, 0.0f,  halfSize
        };
        float tiles = halfSize / 2.0f;
        float[] uvs = {
                0.0f, 0.0f,
                tiles, 0.0f,
                tiles, tiles,
                0.0f, tiles
        };
        int[] indices = {0, 1, 2, 0, 2, 3};
        return new MeshData(positions, uvs, indices);
    }

    // Находит поддерживаемые файлы моделей в папке (по умолчанию models/,
    // меняется через -Dmonospace.models=...), отсортированы по имени.
    private List<Path> findModelFiles() {
        Path dir = Paths.get(System.getProperty("monospace.models", "models"));
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (var files = Files.list(dir)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(ModelLoader::isSupported)
                    .sorted()
                    .toList();
        } catch (IOException e) {
            System.err.println("Failed to scan models directory: " + e.getMessage());
            return List.of();
        }
    }

    // Загружает модели; те, что не удалось прочитать, пропускает с сообщением.
    private List<LoadedModel> loadAllModels(List<Path> files) {
        List<LoadedModel> loaded = new ArrayList<>();
        for (Path file : files) {
            try {
                loaded.add(new LoadedModel(file.getFileName().toString(), ModelLoader.load(file.toString())));
            } catch (Exception e) {
                System.err.println("Skipping model " + file.getFileName() + ": " + e.getMessage());
            }
        }
        return loaded;
    }

    // Раскладывает модели в ряд по оси X с зазором, центрируя весь ряд в начале координат.
    private void layoutModels(List<LoadedModel> models) {
        float totalWidth = 0f;
        for (LoadedModel m : models) {
            totalWidth += widthOf(m.model()) + MODEL_GAP;
        }
        totalWidth -= MODEL_GAP;

        float cursor = -totalWidth / 2f;
        for (LoadedModel m : models) {
            float[] bounds = boundsX(m.model());
            float offset = cursor - bounds[0]; // левый край модели ставим на cursor
            addModelToScene(m, offset);
            cursor += (bounds[1] - bounds[0]) + MODEL_GAP;
        }
    }

    // Создаёт объекты сцены для всех сеток одной модели на заданном смещении по X.
    private void addModelToScene(LoadedModel loaded, float xOffset) {
        Model model = loaded.model();
        for (int i = 0; i < model.meshes.size(); i++) {
            GameObject object = new GameObject(loaded.name() + "_" + i);
            object.setMesh(new Mesh(model.meshes.get(i)));
            object.setMaterial(model.materials.get(model.meshMaterialIndices.get(i)));
            object.transform().setPosition(xOffset, 0f, 0f);
            scene.add(object);
        }
    }

    // Ширина модели по X (по граничным вершинам).
    private float widthOf(Model model) {
        float[] bounds = boundsX(model);
        return bounds[1] - bounds[0];
    }

    // Минимальная и максимальная X-координата всех вершин модели.
    private float[] boundsX(Model model) {
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        for (MeshData data : model.meshes) {
            for (int i = 0; i < data.positions.length; i += 3) {
                float x = data.positions[i];
                min = Math.min(min, x);
                max = Math.max(max, x);
            }
        }
        return min <= max ? new float[] {min, max} : new float[] {0f, 0f};
    }

    // Процедурный куб 1x1x1 с UV и индексами (по 4 вершины на грань,
    // чтобы у каждой грани были свои текстурные координаты).
    private MeshData cubeMeshData() {
        float[] positions = {
                // передняя грань (z = +0.5)
                -0.5f, -0.5f,  0.5f,   0.5f, -0.5f,  0.5f,   0.5f,  0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,
                // задняя грань (z = -0.5)
                -0.5f, -0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,   0.5f,  0.5f, -0.5f,   0.5f, -0.5f, -0.5f,
                // левая грань (x = -0.5)
                -0.5f, -0.5f, -0.5f,  -0.5f, -0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,  -0.5f,  0.5f, -0.5f,
                // правая грань (x = +0.5)
                 0.5f, -0.5f,  0.5f,   0.5f, -0.5f, -0.5f,   0.5f,  0.5f, -0.5f,   0.5f,  0.5f,  0.5f,
                // нижняя грань (y = -0.5)
                -0.5f, -0.5f, -0.5f,   0.5f, -0.5f, -0.5f,   0.5f, -0.5f,  0.5f,  -0.5f, -0.5f,  0.5f,
                // верхняя грань (y = +0.5)
                -0.5f,  0.5f,  0.5f,   0.5f,  0.5f,  0.5f,   0.5f,  0.5f, -0.5f,  -0.5f,  0.5f, -0.5f
        };
        float[] uvs = {
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1
        };
        int[] indices = {
                 0,  1,  2,   0,  2,  3,   // передняя
                 4,  5,  6,   4,  6,  7,   // задняя
                 8,  9, 10,   8, 10, 11,   // левая
                12, 13, 14,  12, 14, 15,   // правая
                16, 17, 18,  16, 18, 19,   // нижняя
                20, 21, 22,  20, 22, 23    // верхняя
        };
        return new MeshData(positions, uvs, indices);
    }

    // Процедурная шахматная текстура 128x128 — для проверки пути загрузки текстур.
    private Texture checkerTexture() {
        int cells = 8;
        int cellSize = 16;
        int size = cells * cellSize;
        byte[] pixels = new byte[size * size * 4];

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean bright = ((x / cellSize) + (y / cellSize)) % 2 == 0;
                byte value = (byte) (bright ? 235 : 45);
                int index = (y * size + x) * 4;
                pixels[index] = value;
                pixels[index + 1] = value;
                pixels[index + 2] = value;
                pixels[index + 3] = (byte) 255;
            }
        }
        return Texture.fromRgba(size, size, pixels);
    }

    private void loop() {
        // Почти чёрный фон: в ASCII-режиме «пустота» останется без символов.
        // Фон строго чёрный: в ASCII-режиме любая яркость фона превращалась бы
        // в символы в пустоте, а пустота должна оставаться пустой.
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);

        double previousTime = glfwGetTime();
        int frameCount = 0;
        double fpsTimer = 0.0;
        int fpsFrames = 0;

        while ( !glfwWindowShouldClose(window) ) {
            // deltaTime — секунды с прошлого кадра. Ограничение сверху не даёт камере
            // «телепортироваться» после паузы или перетаскивания окна.
            double now = glfwGetTime();
            float deltaTime = (float) ( now - previousTime );
            previousTime = now;
            deltaTime = Math.min(deltaTime, 0.1f);

            // Какие клавиши зажаты: -1, 0 или 1 на каждую ось движения
            float turn = pressed(GLFW_KEY_Q) - pressed(GLFW_KEY_E);
            float forward = pressed(GLFW_KEY_W) - pressed(GLFW_KEY_S);
            float strafe = pressed(GLFW_KEY_D) - pressed(GLFW_KEY_A);
            float vertical = pressed(GLFW_KEY_SPACE)
                    - Math.max(pressed(GLFW_KEY_LEFT_SHIFT), pressed(GLFW_KEY_RIGHT_SHIFT));

            camera.update(deltaTime, turn, forward, strafe, vertical);

            render();

            // Отладочный скриншот на 3-м кадре.
            if (screenshotPath != null && frameCount == 2) {
                saveScreenshot(screenshotPath);
            }

            glfwSwapBuffers(window);
            glfwPollEvents();

            // Счётчик FPS в заголовке окна (обновляем дважды в секунду).
            fpsFrames++;
            fpsTimer += deltaTime;
            if (fpsTimer >= 0.5) {
                int fps = (int) Math.round(fpsFrames / fpsTimer);
                glfwSetWindowTitle(window, "Monospace | FPS: " + fps);
                fpsFrames = 0;
                fpsTimer = 0.0;
            }

            // Автозавершение только в режиме проверки (см. поле smokeTest).
            if (smokeTest && ++frameCount >= 120) {
                glfwSetWindowShouldClose(window, true);
            }
        }
    }

    // Собирает видимые объекты сцены в список (один раз за кадр для всех проходов).
    private void collectRenderList() {
        renderList.clear();
        scene.forEach(object -> {
            if (object.visible() && object.mesh() != null && object.material() != null) {
                renderList.add(object);
            }
        });
    }

    // Разветвляет на ASCII и полигональный режимы; оба используют растеризацию.
    private void render() {
        collectRenderList();

        // Теневой проход: сцена рисуется с позиции солнца в карту глубины.
        // После него обязательно восстанавливаем вьюпорт — теневой проход рисовал в 2048×2048.
        if (shadowsEnabled) {
            shadowMap.update(scene.sun(), renderList);
            shadowMap.render(shadowShader, renderList);
            glViewport(0, 0, framebufferWidth, framebufferHeight);
        }

        if (asciiMode) {
            // ASCII: сцена в FBO, затем по ячейкам подбираем символы.
            framebuffer.bind();
            glEnable(GL_DEPTH_TEST);
            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            renderScene(shader);
            framebuffer.generateMipmaps();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            renderAsciiPass(framebuffer.colorTexture(), framebufferWidth, framebufferHeight);
        } else {
            renderPolygon();
        }
    }

    // Полигональный режим: обычный растеризованный вывод с освещением.
    private void renderPolygon() {
        glViewport(0, 0, framebufferWidth, framebufferHeight);
        glEnable(GL_DEPTH_TEST);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        renderScene(shader);
    }

    // ASCII-проход: читает текстуру сцены и атлас символов, рисует один полноэкранный треугольник.
    private void renderAsciiPass(int sceneTexture, int texWidth, int texHeight) {
        glViewport(0, 0, framebufferWidth, framebufferHeight);
        glDisable(GL_DEPTH_TEST);
        glClear(GL_COLOR_BUFFER_BIT);

        asciiShader.bind();
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneTexture);
        asciiShader.setInt("uScene", 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glyphAtlas.texture().id());
        asciiShader.setInt("uGlyphs", 1);
        asciiShader.setVector2f("uResolution", texWidth, texHeight);
        asciiShader.setVector2f("uWindowRes", framebufferWidth, framebufferHeight);
        asciiShader.setFloat("uCellSize", cellSize);
        asciiShader.setInt("uPaletteIndex", paletteIndex);
        // Число символов берём из атласа: раньше в шейдере была константа 10,
        // а глифов 9 — выборка смещалась и символы накладывались друг на друга.
        asciiShader.setFloat("uGlyphCount", GlyphAtlas.CHARS.length());
        // Подгонка яркости ASCII под полигональный режим (символ занимает часть ячейки).
        // На мелких ячейках мипмапы усредняют символ, и он выглядит тусклее —
        // компенсируем яркость обратно пропорционально размеру (с ограничением).
        float smallCellBoost = Math.min(2.0f, Math.max(1.0f, 16.0f / cellSize));
        asciiShader.setFloat("uGlyphGain", GLYPH_GAIN * smallCellBoost);
        asciiShader.setFloat("uBackground", GLYPH_BACKGROUND);
        asciiShader.setFloat("uExposure", ASCII_EXPOSURE * smallCellBoost);

        GL30.glBindVertexArray(fullscreenVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL30.glBindVertexArray(0);
        asciiShader.unbind();
    }

    // Рисует все объекты сцены с освещением в текущий framebuffer.
    private void renderScene(Shader shader) {
        shader.bind();
        shader.setMatrix4("uView", camera.viewMatrix());
        shader.setMatrix4("uProjection", camera.projectionMatrix());
        shader.setVector3f("uAmbient", scene.ambient());
        shader.setVector3f("uCameraPos", camera.position());
        shader.setInt("uPaletteIndex", paletteIndex);

        // Солнце и его карта теней.
        DirectionalLight sun = scene.sun();
        shader.setInt("uShadowEnabled", shadowsEnabled ? 1 : 0);
        shader.setVector3f("uSunDirection", sun.direction);
        shader.setVector3f("uSunColor", sun.color);
        shader.setFloat("uSunIntensity", sun.intensity);
        shader.setMatrix4("uLightViewProjection", shadowMap.lightViewProjection());
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, shadowMap.depthTexture());
        shader.setInt("uShadowMap", 2);

        applyLights(shader);

        for (GameObject object : renderList) {
            shader.setMatrix4("uModel", object.worldMatrix());
            object.material().apply(shader);
            object.mesh().draw();
        }

        shader.unbind();
    }

    // Собирает источники света: явные лампы сцены + светящиеся объекты
    // (их мировая позиция, цвет и яркость становятся точечным источником).
    private void applyLights(Shader shader) {
        int index = 0;

        for (Light light : scene.lights()) {
            if (index >= MAX_LIGHTS) break;
            setLight(shader, index++, light.position, light.color, light.intensity);
        }

        for (GameObject object : renderList) {
            if (index >= MAX_LIGHTS) break;
            Material material = object.material();
            if (material.emissiveIntensity() <= 0.0f) continue;
            object.worldMatrix().getTranslation(lightPosition);
            setLight(shader, index++, lightPosition, material.emissiveColor(), material.emissiveIntensity());
        }

        shader.setInt("uLightCount", index);
    }

    private void setLight(Shader shader, int i, Vector3f position, Vector3f color, float intensity) {
        shader.setVector3f("uLightPositions[" + i + "]", position);
        shader.setVector3f("uLightColors[" + i + "]", color);
        shader.setFloat("uLightIntensities[" + i + "]", intensity);
    }

    // Переключает полноэкранный и оконный режимы, сохраняя параметры окна.
    private void toggleFullscreen() {
        if (fullscreen) {
            glfwSetWindowMonitor(window, NULL, windowedX, windowedY, windowedWidth, windowedHeight, GLFW_DONT_CARE);
            fullscreen = false;
        } else {
            try (MemoryStack stack = stackPush()) {
                IntBuffer x = stack.mallocInt(1);
                IntBuffer y = stack.mallocInt(1);
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                glfwGetWindowPos(window, x, y);
                glfwGetWindowSize(window, w, h);
                windowedX = x.get(0);
                windowedY = y.get(0);
                windowedWidth = w.get(0);
                windowedHeight = h.get(0);
            }
            GLFWVidMode vidmode = glfwGetVideoMode(glfwGetPrimaryMonitor());
            glfwSetWindowMonitor(window, glfwGetPrimaryMonitor(), 0, 0, vidmode.width(), vidmode.height(), GLFW_DONT_CARE);
            fullscreen = true;
        }
    }

    // 1, если клавиша зажата, иначе 0.
    private int pressed(int key) {
        return keys[key] ? 1 : 0;
    }

    // Сохраняет текущий кадр в PNG (для отладки «вслепую»).
    private void saveScreenshot(String path) {
        int w = framebufferWidth;
        int h = framebufferHeight;
        ByteBuffer pixels = memAlloc(w * h * 4);
        try {
            glReadBuffer(GL_BACK);
            glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = (y * w + x) * 4;
                    int r = pixels.get(i) & 0xFF;
                    int g = pixels.get(i + 1) & 0xFF;
                    int b = pixels.get(i + 2) & 0xFF;
                    image.setRGB(x, h - 1 - y, (0xFF << 24) | (r << 16) | (g << 8) | b);
                }
            }
            ImageIO.write(image, "png", new File(path));
            System.out.println("Screenshot saved: " + path);
        } catch (IOException e) {
            System.err.println("Failed to save screenshot: " + e.getMessage());
        } finally {
            memFree(pixels);
        }
    }

    // В полёте прячем и захватываем курсор, в редакторе возвращаем обычную стрелку.
    private void applyCursorMode() {
        boolean firstPerson = camera.mode() == Camera.Mode.FIRST_PERSON;

        glfwSetInputMode(window, GLFW_CURSOR,
                firstPerson ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL);

        // Новая точка отсчёта для смещения мыши: иначе после переключения
        // курсор «прыгает» и камера дёргается.
        try ( MemoryStack stack = stackPush() ) {
            DoubleBuffer pX = stack.mallocDouble(1);
            DoubleBuffer pY = stack.mallocDouble(1);
            glfwGetCursorPos(window, pX, pY);
            lastMouseX = pX.get(0);
            lastMouseY = pY.get(0);
        }

        // Облёт мышью в редакторе начинается только с новой зажатой ЛКМ.
        dragging = false;
    }

    private void cleanup() {
        // Сначала ресурсы OpenGL сцены, шейдеров и FBO, пока контекст ещё жив
        scene.destroy();
        framebuffer.destroy();
        glyphAtlas.destroy();
        shader.cleanup();
        asciiShader.cleanup();
        shadowShader.cleanup();
        shadowMap.cleanup();
        GL30.glDeleteVertexArrays(fullscreenVao);

        glfwFreeCallbacks(window);
        glfwDestroyWindow(window);

        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }

    // Модель с именем файла — для раскладки в сцене.
    private record LoadedModel(String name, Model model) {}
}
