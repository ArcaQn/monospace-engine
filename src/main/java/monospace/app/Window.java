package monospace.app;

import monospace.camera.Camera;
import monospace.camera.PlayerPose;
import monospace.config.EngineConfig;
import monospace.gfx.BlockMaterials;
import monospace.gfx.BlockTextures;
import monospace.gfx.Material;
import monospace.render.Renderer;
import monospace.scene.Scene;
import monospace.world.World;
import monospace.world.WorldCatalog;
import monospace.world.WorldManager;
import monospace.world.WorldPortal;
import monospace.world.block.BlockType;

import org.lwjgl.PointerBuffer;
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
import java.util.Map;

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
    // Монитор, на котором открывается полноэкранное окно.
    private long fullscreenMonitor;
    private int windowedX = 100;
    private int windowedY = 100;
    private int windowedWidth;
    private int windowedHeight;

    private int framebufferWidth;
    private int framebufferHeight;

    private Camera camera;
    private Scene scene;
    private Renderer renderer;
    // Миры: активный загружен, остальные хранят только состояние.
    private WorldManager worlds;
    // Материалы блоков общие для всех миров, текстуры не дублируются.
    private Map<BlockType, Material> sharedMaterials;
    // Чанки мира: подгружаются и выгружаются каждый кадр по позиции камеры.
    private WorldChunks worldChunks;
    // Установка и разрушение блоков.
    private BlockInteraction blockInteraction;
    // Инструмент выделения структуры по F7.
    private StructureSelectionTool structureSelection;
    // Движение игрока: гравитация и коллизии.
    private PlayerController player;

    private int frameCount;
    private int autoPortalFrames;
    private boolean previousLeftClick;
    private boolean previousRightClick;
    private int autoPortalIndex;
    private boolean worldStarted;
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

        selectMonitor();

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

        // В оконном режиме пытаемся поставить окно на выбранный монитор.
        // На Wayland позицию окна задаёт композитор, и этот вызов игнорируется.
        if (!config.fullscreen) {
            placeWindowOnSelectedMonitor();
        }

        // На Wayland полноэкранный режим, включённый до показа окна, оставляет
        // окно невидимым. Поэтому сначала показываем окно, затем растягиваем его.
        glfwShowWindow(window);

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

        camera = new Camera(config.cameraFirstPerson, config.cameraFov);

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

        System.out.println("OpenGL: " + glGetString(GL_VERSION));
        System.out.println("Renderer: " + glGetString(GL_RENDERER));

        // Обязательные ресурсы проверяем до сцены: без текстуры-заглушки
        // движок должен остановиться с понятной ошибкой, а не стартовать.
        BlockTextures.verifyPlaceholder();

        sharedMaterials = BlockMaterials.createAll();
        player = new PlayerController(null);
        WorldCatalog catalog = WorldCatalog.load(config);
        worlds = new WorldManager(config, catalog, sharedMaterials, player,
                new WorldManager.Listener() {
                    @Override
                    public void onWorldChanged(World world, PlayerPose pose) {
                        // Все системы окна переключаются на ресурсы нового мира.
                        scene = world.scene();
                        worldChunks = world.worldChunks();
                        blockInteraction = world.interaction();
                        if (structureSelection != null) {
                            structureSelection.clear();
                        }
                        player.setWorld(world.chunks());
                        // При старте уважаем camera.firstPerson; при переходах
                        // игрок уже в режиме от первого лица.
                        if (worldStarted || config.cameraFirstPerson) {
                            camera.setPose(pose);
                        }
                        worldStarted = true;
                        applyCursorMode();
                    }
                });
        worlds.start();
        structureSelection = new StructureSelectionTool(config.structureSelectionEnabled);

        renderer = new Renderer(config, framebufferWidth, framebufferHeight);
        if (config.debugOverlay) {
            renderer.toggleDebug();
            renderer.setDebugLines(debugLines());
        }
    }

    // Выбирает монитор для полноэкранного режима. Пустая настройка означает
    // монитор по умолчанию: на Windows/X11 — главный, на Wayland — первый
    // из списка композитора, потому что понятия «главный» там нет.
    // Имя монитора (например, DP-5) надёжнее индекса: порядок мониторов
    // может меняться после переподключения.
    private void selectMonitor() {
        PointerBuffer monitors = glfwGetMonitors();
        if (monitors == null || monitors.limit() == 0) {
            throw new IllegalStateException("No monitors found");
        }

        long primary = glfwGetPrimaryMonitor();
        fullscreenMonitor = primary != NULL ? primary : monitors.get(0);

        System.out.println("Monitors:");
        for (int i = 0; i < monitors.limit(); i++) {
            long monitor = monitors.get(i);
            GLFWVidMode mode = glfwGetVideoMode(monitor);
            String resolution = mode != null ? mode.width() + "x" + mode.height() : "unknown";
            System.out.println("  " + i + ": " + glfwGetMonitorName(monitor) + " " + resolution
                    + (monitor == primary ? " (default)" : ""));
        }

        if (config.windowMonitor != null) {
            long selected = findMonitor(monitors, config.windowMonitor);
            if (selected != NULL) {
                fullscreenMonitor = selected;
            } else {
                System.err.println("Monitor not found: " + config.windowMonitor
                        + ", using default monitor");
            }
        }

        System.out.println("Using monitor: " + glfwGetMonitorName(fullscreenMonitor));
    }

    // Ищет монитор по имени или по индексу из списка, напечатанного выше.
    private long findMonitor(PointerBuffer monitors, String selector) {
        for (int i = 0; i < monitors.limit(); i++) {
            long monitor = monitors.get(i);
            if (selector.equals(glfwGetMonitorName(monitor)) || selector.equals(Integer.toString(i))) {
                return monitor;
            }
        }
        return NULL;
    }

    // Центрирует оконный режим на выбранном мониторе. Если window.monitor
    // не задан, оставляем позицию на усмотрение оконного менеджера.
    private void placeWindowOnSelectedMonitor() {
        if (config.windowMonitor == null) {
            return;
        }
        // На Wayland приложение не может задать позицию окна: это решает
        // композитор. Вызов glfwSetWindowPos там вернул бы ошибку.
        if (glfwGetPlatform() == GLFW_PLATFORM_WAYLAND) {
            return;
        }
        try (MemoryStack stack = stackPush()) {
            IntBuffer x = stack.mallocInt(1);
            IntBuffer y = stack.mallocInt(1);
            IntBuffer width = stack.mallocInt(1);
            IntBuffer height = stack.mallocInt(1);
            glfwGetMonitorWorkarea(fullscreenMonitor, x, y, width, height);

            int windowX = x.get(0) + (width.get(0) - windowedWidth) / 2;
            int windowY = y.get(0) + (height.get(0) - windowedHeight) / 2;
            glfwSetWindowPos(window, windowX, windowY);
        }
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
            // F7 — инструмент выделения структуры (если разрешён конфигом).
            case GLFW_KEY_F7 -> {
                if (config.structureSelectionEnabled) {
                    structureSelection.toggle();
                } else {
                    System.out.println("Structure selection is disabled "
                            + "(structure.selectionEnabled=false)");
                }
            }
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
        // FPS считаем по реальному времени, а не по deltaTime: deltaTime
        // ограничен сверху и при просадках занижает знаменатель.
        double fpsWindowStart = glfwGetTime();
        int fpsFrames = 0;

        while (!glfwWindowShouldClose(window)) {
            // deltaTime — секунды с прошлого кадра. Ограничение сверху не даёт
            // камере «телепортироваться» после паузы или перетаскивания окна.
            double now = glfwGetTime();
            float deltaTime = Math.min((float) (now - previousTime), 0.1f);
            previousTime = now;

            update(deltaTime);
            updateDebugOverlay(deltaTime);
            renderer.render(scene, camera, worlds.active().environment(),
                    structureSelection.box());
            saveScreenshotIfNeeded();

            glfwSwapBuffers(window);
            glfwPollEvents();

            fpsFrames++;
            double fpsNow = glfwGetTime();
            double fpsElapsed = fpsNow - fpsWindowStart;
            if (fpsElapsed >= 0.5) {
                updateWindowTitle(fpsFrames, fpsElapsed);
                fpsFrames = 0;
                fpsWindowStart = fpsNow;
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
        worlds.update(camera, deltaTime);

        // Блоки трогаем только в режиме от первого лица: в облёте ЛКМ
        // занята вращением камеры.
        boolean firstPerson = camera.mode() == Camera.Mode.FIRST_PERSON;
        boolean rawLeftDown = input.mouseDown(GLFW_MOUSE_BUTTON_LEFT);
        boolean leftPressed = rawLeftDown && !previousLeftClick;
        previousLeftClick = rawLeftDown;
        boolean leftDown = firstPerson && rawLeftDown;

        boolean rawRightDown = input.mouseDown(GLFW_MOUSE_BUTTON_RIGHT);
        boolean rightPressed = rawRightDown && !previousRightClick;
        previousRightClick = rawRightDown;

        if (structureSelection.active()) {
            // ЛКМ задаёт угол по самому блоку, ПКМ — по соседней клетке,
            // то есть без кликнутого блока.
            if (firstPerson && leftPressed) {
                structureSelection.onClick(camera, worldChunks.manager(),
                        config.interactionReach, false);
            } else if (firstPerson && rightPressed) {
                structureSelection.onClick(camera, worldChunks.manager(),
                        config.interactionReach, true);
            }
            blockInteraction.update(camera, deltaTime, false, false);
        } else {
            blockInteraction.update(camera, deltaTime, leftDown,
                    firstPerson && rawRightDown);
        }

        // Переход выполняем после обработки блоков: выгружать мир из середины
        // BlockInteraction небезопасно.
        WorldPortal portal = blockInteraction.takePendingPortal();
        if (portal != null) {
            worlds.usePortal(portal, camera.pose());
        }

        // Отладочный автопереход: позволяет проверить цепочку миров в smoke-тесте.
        // Несколько id можно перечислить через запятую.
        if (config.autoPortal != null) {
            String[] ids = config.autoPortal.split("\\s*,\\s*");
            autoPortalFrames++;
            if (autoPortalIndex < ids.length
                    && autoPortalFrames >= config.autoPortalFrame * (autoPortalIndex + 1)) {
                String portalId = ids[autoPortalIndex++];
                WorldPortal automatic = worlds.active().portal(portalId);
                if (automatic != null) {
                    worlds.usePortal(automatic, camera.pose());
                } else {
                    System.err.println("Auto portal not found: " + portalId);
                }
            }
        }
    }

    private void updateWindowTitle(int fpsFrames, double elapsedSeconds) {
        lastFps = (int) Math.round(fpsFrames / Math.max(elapsedSeconds, 1.0e-6));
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
                "world: " + worlds.active().config().name()
                        + " (" + worlds.active().config().id() + ")",
                "camera: x=" + format(camera.position().x)
                        + " y=" + format(camera.position().y)
                        + " z=" + format(camera.position().z),
                "mode: " + camera.mode(),
                "chunks: loaded=" + worldChunks.manager().loadedCount()
                        + "/" + targetChunkCount()
                        + " radius=" + worlds.active().config().chunk().radiusXZ()
                        + "/" + worlds.active().config().chunk().radiusY(),
                "section: " + worlds.active().config().chunk().sizeXZ()
                        + "x" + worlds.active().config().chunk().sizeY()
                        + "x" + worlds.active().config().chunk().sizeXZ(),
                "render: ascii=" + renderer.asciiMode()
                        + " palette=" + renderer.paletteIndex()
                        + " cell=" + renderer.cellSize()
                        + " fade=" + renderer.fadeEnabled(),
                "fog: start=" + format(config.fogStart)
                        + " end=" + format(config.fogEnd)
                        + " vertical=" + format(config.fogVertical),
                "gravity: " + player.gravityEnabled(),
                "structure select: " + (structureSelection.enabled()
                        ? (structureSelection.active() ? "on" : "off")
                        : "disabled"));
    }

    private int targetChunkCount() {
        var chunk = worlds.active().config().chunk();
        int xz = chunk.radiusXZ() * 2 + 1;
        int y = chunk.radiusY() * 2 + 1;
        return xz * xz * y;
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
        GLFWVidMode videoMode = glfwGetVideoMode(fullscreenMonitor);
        if (videoMode == null) {
            System.err.println("Cannot get video mode, staying windowed");
            fullscreen = false;
            return;
        }
        glfwSetWindowMonitor(window, fullscreenMonitor, 0, 0,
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
        worlds.dispose();
        renderer.destroy();
        for (Material material : sharedMaterials.values()) {
            material.destroy();
        }

        glfwFreeCallbacks(window);
        glfwDestroyWindow(window);

        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }
}
