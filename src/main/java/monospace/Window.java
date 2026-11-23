package monospace;

import org.joml.Matrix4f;
import org.lwjgl.*;
import org.lwjgl.glfw.*;
import org.lwjgl.opengl.*;
import org.lwjgl.system.*;

import java.io.IOException;
import java.nio.*;

import static org.lwjgl.glfw.Callbacks.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryStack.*;
import static org.lwjgl.system.MemoryUtil.*;

public class Window {

    // Дескриптор («номерок») окна
    private long window;

    // Наш треугольник
    private Mesh mesh;

    // Создаём объект на основе Shader
    private Shader shader;

    // Орбитальная камера вокруг центра мира (0, 0, 0)
    private Camera camera;

    // Модельная матрица: куб стоит в центре мира, поэтому она единичная
    private final Matrix4f modelMatrix = new Matrix4f();

    // Состояние перетаскивания мышью: вращаем камеру только с зажатой ЛКМ
    private boolean dragging;
    private double lastMouseX;
    private double lastMouseY;

    // Состояние клавиш: true — зажата. Индекс — код клавиши GLFW.
    private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];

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

        mesh = new Mesh(new float[] {
                -0.5f, -0.5f, 0.0f,
                0.5f, -0.5f, 0.0f,
                -0.5f,  0.5f, 0.0f,

                0.5f, -0.5f, 0.0f,
                -0.5f,  0.5f, 0.0f,
                0.5f, 0.5f, 0.0f
        });
    }

    private void loop() {
        glClearColor(0.067f, 0.067f, 0.106f, 1.0f);

        double previousTime = glfwGetTime();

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

            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

            shader.bind();
            // Model/View/Projection передаём как uniform: шейдер сам умножает их на вершину
            shader.setMatrix4("uModel", modelMatrix);
            shader.setMatrix4("uView", camera.viewMatrix());
            shader.setMatrix4("uProjection", camera.projectionMatrix());
            mesh.draw();
            shader.unbind();

            glfwSwapBuffers(window);
            glfwPollEvents();
        }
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
        // Сначала объекты OpenGL, пока контекст ещё жив
        shader.cleanup();
        mesh.destroy();

        glfwFreeCallbacks(window);
        glfwDestroyWindow(window);

        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }
}