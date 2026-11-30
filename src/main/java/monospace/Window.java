package monospace;

import org.lwjgl.*;
import org.lwjgl.glfw.*;
import org.lwjgl.opengl.*;
import org.lwjgl.system.*;

import java.io.IOException;
import java.nio.*;
import java.nio.file.*;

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

                    // Остальные клавиши храним как состояние: движение считается
                    // в каждом кадре с учётом deltaTime.
                    if ( key < 0 || key > GLFW_KEY_LAST )
                        return;

                    if ( action == GLFW_PRESS )
                        keys[key] = true;
                    else if ( action == GLFW_RELEASE )
                        keys[key] = false;
                });

        try ( MemoryStack stack = stackPush() ) {
            IntBuffer pWidth = stack.mallocInt(1);
            IntBuffer pHeight = stack.mallocInt(1);

            glfwGetWindowSize(window, pWidth, pHeight);

            GLFWVidMode vidmode = glfwGetVideoMode(glfwGetPrimaryMonitor());

            glfwSetWindowPos(
                    window,
                    (vidmode.width() - pWidth.get(0)) / 2,
                    (vidmode.height() - pHeight.get(0)) / 2
            );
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

            glViewport(0, 0, fbWidth.get(0), fbHeight.get(0));
            camera.setAspect(fbWidth.get(0), fbHeight.get(0));
        }

        glfwShowWindow(window);

        shader = new Shader();

        System.out.println("OpenGL: " + glGetString(GL_VERSION));
        System.out.println("Видеокарта: " + glGetString(GL_RENDERER));

        scene = new Scene();
        buildScene();
    }

    // Собирает тестовую сцену: загруженную модель (или процедурный куб)
    // плюс светящийся объект для демонстрации излучения.
    private void buildScene() {
        String modelPath = System.getProperty("monospace.model", "models/cube.obj");

        if (Files.exists(Paths.get(modelPath))) {
            // Загружаем модель и превращаем каждую её сетку в отдельный объект сцены.
            Model model = ModelLoader.load(modelPath);
            for (int i = 0; i < model.meshes.size(); i++) {
                GameObject object = new GameObject("model_" + i);
                object.setMesh(new Mesh(model.meshes.get(i)));
                object.setMaterial(model.materials.get(model.meshMaterialIndices.get(i)));
                scene.add(object);
            }
        } else {
            // Файла модели нет — показываем процедурный куб с шахматной текстурой,
            // чтобы программа работала и без внешних файлов.
            GameObject cube = new GameObject("cube");
            cube.setMesh(new Mesh(cubeMeshData()));
            cube.setMaterial(new Material().setTexture(checkerTexture()));
            scene.add(cube);
        }

        // Светящийся объект над центром: демонстрация того, что любой объект
        // может быть источником света (цвет + яркость).
        GameObject emissive = new GameObject("emissive");
        emissive.setMesh(new Mesh(cubeMeshData()));
        emissive.setMaterial(new Material()
                .setColor(1.0f, 0.2f, 0.2f)
                .setEmissive(1.0f, 0.1f, 0.05f, 1.5f));
        emissive.transform().setPosition(0.0f, 2.5f, 0.0f).setScale(0.4f, 0.4f, 0.4f);
        scene.add(emissive);
    }

    // Процедурный куб 1x1x1 с нормалями, UV и индексами (по 4 вершины на грань,
    // чтобы у каждой грани были свои нормаль и текстурные координаты).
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
        float[] normals = {
                 0, 0, 1,   0, 0, 1,   0, 0, 1,   0, 0, 1,
                 0, 0, -1,  0, 0, -1,  0, 0, -1,  0, 0, -1,
                -1, 0, 0,  -1, 0, 0,  -1, 0, 0,  -1, 0, 0,
                 1, 0, 0,   1, 0, 0,   1, 0, 0,   1, 0, 0,
                 0, -1, 0,  0, -1, 0,  0, -1, 0,  0, -1, 0,
                 0, 1, 0,   0, 1, 0,   0, 1, 0,   0, 1, 0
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
        return new MeshData(positions, normals, uvs, indices);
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
        glClearColor(0.067f, 0.067f, 0.106f, 1.0f);

        double previousTime = glfwGetTime();
        int frameCount = 0;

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

            glfwSwapBuffers(window);
            glfwPollEvents();

            // Автозавершение только в режиме проверки (см. поле smokeTest).
            if (smokeTest && ++frameCount >= 120) {
                glfwSetWindowShouldClose(window, true);
            }
        }
    }

    // Рисует все видимые объекты сцены: для каждого передаём его мировую матрицу
    // и параметры материала, затем рисуем сетку.
    private void render() {
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        shader.bind();
        shader.setMatrix4("uView", camera.viewMatrix());
        shader.setMatrix4("uProjection", camera.projectionMatrix());

        scene.forEach(object -> {
            if (!object.visible() || object.mesh() == null || object.material() == null) {
                return;
            }
            shader.setMatrix4("uModel", object.worldMatrix());
            object.material().apply(shader);
            object.mesh().draw();
        });

        shader.unbind();
    }

    // 1, если клавиша зажата, иначе 0.
    private int pressed(int key) {
        return keys[key] ? 1 : 0;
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
        // Сначала ресурсы OpenGL сцены и шейдера, пока контекст ещё жив
        scene.destroy();
        shader.cleanup();

        glfwFreeCallbacks(window);
        glfwDestroyWindow(window);

        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }
}
