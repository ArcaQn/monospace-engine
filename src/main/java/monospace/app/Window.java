package monospace.app;

import monospace.camera.Camera;
import monospace.config.EngineConfig;
import monospace.gfx.BlockTextures;
import monospace.render.Renderer;
import monospace.scene.Scene;

import org.lwjgl.Version;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.nio.DoubleBuffer;
import java.nio.IntBuffer;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.Callbacks.glfwFreeCallbacks;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * Окно и главный цикл: создаёт контекст OpenGL, принимает ввод и передаёт
 * сцену и камеру в {@link Renderer}. Всё, что связано с рисованием, живёт
 * в рендерере; здесь — только окно, ввод и порядок обновления за кадр.
 */
public class Window {

    private final EngineConfig config;
    private final Input input = new Input();

    // Дескриптор («номерок») окна.
    private long window;

    // Полноэкранный режим и запомненное положение окна, чтобы вернуться назад.
    private boolean fullscreen;
    private int windowedX = 100;
    private int windowedY = 100;
    private int windowedWidth;
    private int windowedHeight;

    private int framebufferWidth;
    private int framebufferHeight;

    private Camera camera;
    private Scene scene;
    private Renderer renderer;
    // Чанки мира: подгружаются и выгружаются каждый кадр по позиции камеры.
    private WorldChunks worldChunks;
    // Установка и разрушение блоков.
    private BlockInteraction blockInteraction;
    // Движение игрока: гравитация и коллизии.
    private PlayerController player;

    private int frameCount;
    private int lastFps;
    // Панель по F5 обновляется не каждый кадр: перерисовка текста дороже, чем кадр.
    private float debugRefreshTimer;

    public Window() {
        this.config = EngineConfig.load();
        this.windowedWidth = config.windowWidth;
        this.windowedHeight = config.windowHeight;
    }

    public void run() throws IOException {
        System.out.println("Hello LWJGL " + Version.getVersion() + "!");

        init();
        loop();
        cleanup();
    }

    private void init() throws IOException {
        GLFWErrorCallback.createPrint(System.err).set();

        if (!glfwInit()) {
            throw new IllegalStateException("Unable to initialize GLFW");
        }

        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 6);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);

        window = glfwCreateWindow(config.windowWidth, config.windowHeight, config.title, NULL, NULL);
        if (window == NULL) {
            throw new RuntimeException("Failed to create the GLFW window");
        }

        registerCallbacks();

        if (config.fullscreen) {
            enterFullscreen();
        } else {
            fullscreen = false;
        }

        // Контекст делаем текущим до любых вызовов OpenGL.
        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        glfwSwapInterval(config.vsync ? 1 : 0);
        glEnable(GL_DEPTH_TEST);
        // Фон кадра — цвет неба. Альфа нулевая: в ASCII-проходе по ней видно,
        // где именно прошла геометрия, и край неба получается мягким.
        glClearColor(config.clearR, config.clearG, config.clearB, 0.0f);

        camera = new Camera(config.cameraFirstPerson);

        // Берём framebuffer, а не размер окна: при масштабировании DPI они различаются.
        glfwSetFramebufferSizeCallback(window, (win, width, height) -> {
            framebufferWidth = width;
            framebufferHeight = height;
            glViewport(0, 0, width, height);
            camera.setAspect(width, height);
            if (renderer != null) {
                renderer.resize(width, height);
            }
        });

        readInitialFramebufferSize();

        glfwShowWindow(window);

        System.out.println("OpenGL: " + glGetString(GL_VERSION));
        System.out.println("Renderer: " + glGetString(GL_RENDERER));

        // Обязательные ресурсы проверяем до сцены: без текстуры-заглушки
        // движок должен остановиться с понятной ошибкой, а не стартовать.
        BlockTextures.verifyPlaceholder();

        scene = new Scene();
        worldChunks = DemoScene.build(scene, config);
        player = new PlayerController(worldChunks.manager());
        blockInteraction = new BlockInteraction(worldChunks.manager(), scene, config, player);

        renderer = new Renderer(config, framebufferWidth, framebufferHeight);
        if (config.debugOverlay) {
            renderer.toggleDebug();
            renderer.setDebugLines(debugLines());
        }

        // В режиме полёта курсор нужно захватить сразу, иначе мышь не оборачивает вид.
        applyCursorMode();
    }

    private void registerCallbacks() {
        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> {
            handleKeyAction(key, action);
            input.onKey(key, action);
        });

        glfwSetMouseButtonCallback(window, (win, button, action, mods) -> {
            input.onMouseButton(button, action);
            if (button == GLFW_MOUSE_BUTTON_LEFT && action == GLFW_PRESS) {
                // Запоминаем точку, от которой считаем смещение мыши.
                double[] cursor = cursorPosition(win);
                input.resetPointer(cursor[0], cursor[1]);
            }
        });

        glfwSetCursorPosCallback(window, (win, xPos, yPos) -> {
            float deltaX = input.pointerDeltaX(xPos);
            float deltaY = input.pointerDeltaY(yPos);
            input.resetPointer(xPos, yPos);

            if (camera.mode() == Camera.Mode.FIRST_PERSON) {
                // В этом режиме курсор захвачен, кнопку держать не нужно.
                camera.look(deltaX, deltaY);
            } else if (input.dragging()) {
                camera.orbit(deltaX, deltaY);
            }
        });

        glfwSetScrollCallback(window, (win, xOffset, yOffset) -> camera.zoom(yOffset));
    }

    // Горячие клавиши, которые срабатывают один раз на нажатие.
    private void handleKeyAction(int key, int action) {
        if (key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE) {
            glfwSetWindowShouldClose(window, true);
        }

        // Z/X — размер ячейки ASCII; повтор при удержании.
        if ((action == GLFW_PRESS || action == GLFW_REPEAT) && key == GLFW_KEY_Z) {
            renderer.shrinkCell();
        }
        if ((action == GLFW_PRESS || action == GLFW_REPEAT) && key == GLFW_KEY_X) {
            renderer.growCell();
        }

        if (action != GLFW_PRESS) {
            return;
        }

        switch (key) {
            case GLFW_KEY_F1 -> {
                camera.toggleMode();
                applyCursorMode();
            }
            case GLFW_KEY_F11 -> toggleFullscreen();
            case GLFW_KEY_F2 -> renderer.toggleAsciiMode();
            // F3 — затухание далёких символов в ASCII-режиме.
            case GLFW_KEY_F3 -> renderer.toggleFade();
            // F4 — циклическое переключение палитры.
            case GLFW_KEY_F4 -> renderer.nextPalette();
            // F6 — гравитация вкл/выкл.
            case GLFW_KEY_F6 -> player.toggleGravity();
            // F5 — отладочная панель поверх кадра.
            case GLFW_KEY_F5 -> {
                renderer.toggleDebug();
                if (renderer.debugVisible()) {
                    // Показываем панель сразу, не дожидаясь планового обновления.
                    debugRefreshTimer = 0.0f;
                    renderer.setDebugLines(debugLines());
                }
            }
            default -> {
            }
        }
    }

    // Начальный viewport и aspect: без этого картинка при старте может быть растянута.
    private void readInitialFramebufferSize() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer fbWidth = stack.mallocInt(1);
            IntBuffer fbHeight = stack.mallocInt(1);
            glfwGetFramebufferSize(window, fbWidth, fbHeight);

            framebufferWidth = Math.max(1, fbWidth.get(0));
            framebufferHeight = Math.max(1, fbHeight.get(0));
            glViewport(0, 0, framebufferWidth, framebufferHeight);
            camera.setAspect(framebufferWidth, framebufferHeight);
        }
    }

    private void loop() {
        double previousTime = glfwGetTime();
        double fpsTimer = 0.0;
        int fpsFrames = 0;

        while (!glfwWindowShouldClose(window)) {
            // deltaTime — секунды с прошлого кадра. Ограничение сверху не даёт
            // камере «телепортироваться» после паузы или перетаскивания окна.
            double now = glfwGetTime();
            float deltaTime = Math.min((float) (now - previousTime), 0.1f);
            previousTime = now;

            update(deltaTime);
            updateDebugOverlay(deltaTime);
            renderer.render(scene, camera);
            saveScreenshotIfNeeded();

            glfwSwapBuffers(window);
            glfwPollEvents();

            fpsFrames++;
            fpsTimer += deltaTime;
            if (fpsTimer >= 0.5) {
                updateWindowTitle(fpsFrames, fpsTimer);
                fpsFrames = 0;
                fpsTimer = 0.0;
            }

            // Автозавершение только в режиме проверки (debug.smokeTest).
            if (config.smokeTest && ++frameCount >= config.smokeFrames) {
                glfwSetWindowShouldClose(window, true);
            }
        }
    }

    // deltaTime — секунды с прошлого кадра. Ограничение сверху не даёт камере
    // «телепортироваться» после паузы или перетаскивания окна.
    private float nextDeltaTime(double previousTime) {
        float deltaTime = (float) (glfwGetTime() - previousTime);
        return Math.min(deltaTime, 0.1f);
    }

    // Один кадр игровой логики: ввод, физика, чанки, взаимодействие с блоками.
    private void update(float deltaTime) {
        float turn = input.pressed(GLFW_KEY_Q) - input.pressed(GLFW_KEY_E);
        float forward = input.pressed(GLFW_KEY_W) - input.pressed(GLFW_KEY_S);
        float strafe = input.pressed(GLFW_KEY_D) - input.pressed(GLFW_KEY_A);
        float vertical = input.pressed(GLFW_KEY_SPACE)
                - Math.max(input.pressed(GLFW_KEY_LEFT_SHIFT), input.pressed(GLFW_KEY_RIGHT_SHIFT));

        player.update(camera, deltaTime, turn, forward, strafe, vertical);
        worldChunks.update(camera.position().x, camera.position().y, camera.position().z, deltaTime);

        // Блоки трогаем только в режиме от первого лица: в облёте ЛКМ
        // занята вращением камеры.
        boolean firstPerson = camera.mode() == Camera.Mode.FIRST_PERSON;
        blockInteraction.update(camera, deltaTime,
                firstPerson && input.mouseDown(GLFW_MOUSE_BUTTON_LEFT),
                firstPerson && input.mouseDown(GLFW_MOUSE_BUTTON_RIGHT));
    }

    private void updateWindowTitle(int fpsFrames, double fpsTimer) {
        lastFps = (int) Math.round(fpsFrames / fpsTimer);
        glfwSetWindowTitle(window, config.title + " | FPS: " + lastFps);
    }

    // F5: панель с состоянием камеры, мира и рендеринга прямо на экране.
    private void updateDebugOverlay(float deltaTime) {
        if (!renderer.debugVisible()) {
            return;
        }
        debugRefreshTimer += deltaTime;
        if (debugRefreshTimer < 0.25f) {
            return;
        }
        debugRefreshTimer = 0.0f;
        renderer.setDebugLines(debugLines());
    }

    private List<String> debugLines() {
        return List.of(
                "Monospace debug (F5)",
                "fps: " + lastFps,
                "camera: x=" + format(camera.position().x)
                        + " y=" + format(camera.position().y)
                        + " z=" + format(camera.position().z),
                "mode: " + camera.mode(),
                "chunks: loaded=" + worldChunks.manager().loadedCount()
                        + " radius=" + config.chunkLoadRadiusXZ + "/" + config.chunkLoadRadiusY,
                "section: " + config.chunkSizeXZ + "x" + config.chunkSectionHeight
                        + "x" + config.chunkSizeXZ,
                "render: ascii=" + renderer.asciiMode()
                        + " palette=" + renderer.paletteIndex()
                        + " cell=" + renderer.cellSize()
                        + " fade=" + renderer.fadeEnabled(),
                "fog: start=" + format(config.fogStart)
                        + " end=" + format(config.fogEnd)
                        + " vertical=" + format(config.fogVertical),
                "gravity: " + player.gravityEnabled());
    }

    private static String format(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    // Отладочный скриншот на 3-м кадре.
    private void saveScreenshotIfNeeded() {
        if (config.screenshotPath != null && frameCount == 2) {
            Screenshot.save(config.screenshotPath, framebufferWidth, framebufferHeight);
        }
    }

    // Переключает полноэкранный и оконный режимы, сохраняя параметры окна.
    private void toggleFullscreen() {
        if (fullscreen) {
            glfwSetWindowMonitor(window, NULL, windowedX, windowedY,
                    windowedWidth, windowedHeight, GLFW_DONT_CARE);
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
            enterFullscreen();
        }
    }

    private void enterFullscreen() {
        GLFWVidMode videoMode = glfwGetVideoMode(glfwGetPrimaryMonitor());
        if (videoMode == null) {
            System.err.println("Cannot get video mode, staying windowed");
            fullscreen = false;
            return;
        }
        glfwSetWindowMonitor(window, glfwGetPrimaryMonitor(), 0, 0,
                videoMode.width(), videoMode.height(), GLFW_DONT_CARE);
        fullscreen = true;
    }

    // В полёте прячем и захватываем курсор, в редакторе возвращаем обычную стрелку.
    private void applyCursorMode() {
        boolean firstPerson = camera.mode() == Camera.Mode.FIRST_PERSON;

        glfwSetInputMode(window, GLFW_CURSOR,
                firstPerson ? GLFW_CURSOR_DISABLED : GLFW_CURSOR_NORMAL);

        // Новая точка отсчёта для смещения мыши.
        double[] cursor = cursorPosition(window);
        input.resetPointer(cursor[0], cursor[1]);
        input.stopDragging();
    }

    // Позиция курсора в координатах окна: dx и dy для камеры.
    private double[] cursorPosition(long handle) {
        try (MemoryStack stack = stackPush()) {
            DoubleBuffer x = stack.mallocDouble(1);
            DoubleBuffer y = stack.mallocDouble(1);
            glfwGetCursorPos(handle, x, y);
            return new double[] { x.get(0), y.get(0) };
        }
    }

    private void cleanup() {
        // Ресурсы OpenGL освобождаем, пока контекст ещё жив.
        scene.destroy();
        renderer.destroy();

        glfwFreeCallbacks(window);
        glfwDestroyWindow(window);

        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }
}
