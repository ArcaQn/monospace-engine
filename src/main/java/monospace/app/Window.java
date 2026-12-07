package monospace.app;

import monospace.camera.Camera;
import monospace.config.EngineConfig;
import monospace.render.Renderer;
import monospace.scene.Scene;

import org.lwjgl.Version;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.DoubleBuffer;
import java.nio.IntBuffer;

import javax.imageio.ImageIO;

import static org.lwjgl.glfw.Callbacks.glfwFreeCallbacks;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.NULL;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memFree;

/**
 * Окно и главный цикл: создаёт контекст OpenGL, обрабатывает ввод и передаёт
 * сцену и камеру в {@link Renderer}. Всё, что связано с рисованием, живёт в рендерере.
 */
public class Window {

    private final EngineConfig config;

    // Дескриптор («номерок») окна.
    private long window;

    // Состояние перетаскивания мышью: вращаем камеру только с зажатой ЛКМ.
    private boolean dragging;
    private double lastMouseX;
    private double lastMouseY;

    // Состояние клавиш: true — зажата. Индекс — код клавиши GLFW.
    private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];
    // Состояние кнопок мыши: ЛКМ и ПКМ нужны для блоков, ЛКМ ещё и для облёта.
    private final boolean[] mouseButtons = new boolean[GLFW_MOUSE_BUTTON_LAST + 1];

    // Полноэкранный режим.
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
        // Чёрный фон: в ASCII-режиме любая яркость фона стала бы символами в пустоте.
        glClearColor(config.clearR, config.clearG, config.clearB, 1.0f);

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

        scene = new Scene();
        worldChunks = DemoScene.build(scene, config);
        player = new PlayerController(worldChunks.manager());
        blockInteraction = new BlockInteraction(worldChunks.manager(), scene, config, player);

        renderer = new Renderer(config, framebufferWidth, framebufferHeight);

        // В режиме полёта курсор нужно захватить сразу, иначе мышь не оборачивает вид.
        applyCursorMode();
    }

    private void registerCallbacks() {
        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> {
            if (key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE) {
                glfwSetWindowShouldClose(win, true);
            }

            // F1 — однократное событие: GLFW_REPEAT режим не переключает.
            if (key == GLFW_KEY_F1 && action == GLFW_PRESS) {
                camera.toggleMode();
                applyCursorMode();
            }

            if (key == GLFW_KEY_F11 && action == GLFW_PRESS) {
                toggleFullscreen();
            }

            if (key == GLFW_KEY_F2 && action == GLFW_PRESS) {
                renderer.toggleAsciiMode();
            }

            // F3 — затухание далёких символов в ASCII-режиме.
            if (key == GLFW_KEY_F3 && action == GLFW_PRESS) {
                renderer.toggleFade();
            }

            // F4 — циклическое переключение палитры.
            if (key == GLFW_KEY_F4 && action == GLFW_PRESS) {
                renderer.nextPalette();
            }

            // F6 — гравитация вкл/выкл. Только по нажатию: удержание не повторяет.
            if (key == GLFW_KEY_F6 && action == GLFW_PRESS && player != null) {
                player.toggleGravity();
            }

            // Z/X — размер ячейки ASCII; повтор при удержании.
            if (key == GLFW_KEY_Z && (action == GLFW_PRESS || action == GLFW_REPEAT)) {
                renderer.shrinkCell();
            }
            if (key == GLFW_KEY_X && (action == GLFW_PRESS || action == GLFW_REPEAT)) {
                renderer.growCell();
            }

            if (key < 0 || key > GLFW_KEY_LAST) {
                return;
            }

            if (action == GLFW_PRESS) {
                keys[key] = true;
            } else if (action == GLFW_RELEASE) {
                keys[key] = false;
            }
        });

        glfwSetMouseButtonCallback(window, (win, button, action, mods) -> {
            if (button >= 0 && button <= GLFW_MOUSE_BUTTON_LAST) {
                if (action == GLFW_PRESS) {
                    mouseButtons[button] = true;
                } else if (action == GLFW_RELEASE) {
                    mouseButtons[button] = false;
                }
            }

            if (button != GLFW_MOUSE_BUTTON_LEFT) {
                return;
            }

            if (action == GLFW_PRESS) {
                dragging = true;
                // Запоминаем точку, от которой считаем смещение мыши.
                try (MemoryStack stack = stackPush()) {
                    DoubleBuffer pX = stack.mallocDouble(1);
                    DoubleBuffer pY = stack.mallocDouble(1);
                    glfwGetCursorPos(win, pX, pY);
                    lastMouseX = pX.get(0);
                    lastMouseY = pY.get(0);
                }
            } else if (action == GLFW_RELEASE) {
                dragging = false;
            }
        });

        glfwSetCursorPosCallback(window, (win, xPos, yPos) -> {
            if (camera.mode() == Camera.Mode.FIRST_PERSON) {
                // В этом режиме курсор захвачен, кнопку держать не нужно.
                camera.look(xPos - lastMouseX, yPos - lastMouseY);
                lastMouseX = xPos;
                lastMouseY = yPos;
                return;
            }

            if (!dragging) {
                return;
            }

            camera.orbit(xPos - lastMouseX, yPos - lastMouseY);
            lastMouseX = xPos;
            lastMouseY = yPos;
        });

        glfwSetScrollCallback(window, (win, xOffset, yOffset) -> camera.zoom(yOffset));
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
            // deltaTime — секунды с прошлого кадра. Ограничение сверху не даёт камере
            // «телепортироваться» после паузы или перетаскивания окна.
            double now = glfwGetTime();
            float deltaTime = (float) (now - previousTime);
            previousTime = now;
            deltaTime = Math.min(deltaTime, 0.1f);

            float turn = pressed(GLFW_KEY_Q) - pressed(GLFW_KEY_E);
            float forward = pressed(GLFW_KEY_W) - pressed(GLFW_KEY_S);
            float strafe = pressed(GLFW_KEY_D) - pressed(GLFW_KEY_A);
            float vertical = pressed(GLFW_KEY_SPACE)
                    - Math.max(pressed(GLFW_KEY_LEFT_SHIFT), pressed(GLFW_KEY_RIGHT_SHIFT));

            player.update(camera, deltaTime, turn, forward, strafe, vertical);
            worldChunks.update(camera.position().x, camera.position().y, camera.position().z, deltaTime);

            // Блоки трогаем только в режиме от первого лица: в облёте ЛКМ
            // занята вращением камеры.
            boolean firstPerson = camera.mode() == Camera.Mode.FIRST_PERSON;
            blockInteraction.update(camera, deltaTime,
                    firstPerson && mouseButtons[GLFW_MOUSE_BUTTON_LEFT],
                    firstPerson && mouseButtons[GLFW_MOUSE_BUTTON_RIGHT]);

            renderer.render(scene, camera);

            // Отладочный скриншот на 3-м кадре.
            if (config.screenshotPath != null && frameCount == 2) {
                saveScreenshot(config.screenshotPath);
            }

            glfwSwapBuffers(window);
            glfwPollEvents();

            fpsFrames++;
            fpsTimer += deltaTime;
            if (fpsTimer >= 0.5) {
                int fps = (int) Math.round(fpsFrames / fpsTimer);
                glfwSetWindowTitle(window, config.title + " | FPS: " + fps);
                fpsFrames = 0;
                fpsTimer = 0.0;
            }

            // Автозавершение только в режиме проверки (debug.smokeTest).
            if (config.smokeTest && ++frameCount >= config.smokeFrames) {
                glfwSetWindowShouldClose(window, true);
            }
        }
    }

    // 1, если клавиша зажата, иначе 0.
    private int pressed(int key) {
        return keys[key] ? 1 : 0;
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

        // Новая точка отсчёта для смещения мыши: иначе после переключения
        // курсор «прыгает» и камера дёргается.
        try (MemoryStack stack = stackPush()) {
            DoubleBuffer pX = stack.mallocDouble(1);
            DoubleBuffer pY = stack.mallocDouble(1);
            glfwGetCursorPos(window, pX, pY);
            lastMouseX = pX.get(0);
            lastMouseY = pY.get(0);
        }

        dragging = false;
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
