package monospace;

import org.lwjgl.*;
import org.lwjgl.glfw.*;
import org.lwjgl.opengl.*;
import org.lwjgl.system.*;

import java.nio.*;

import static org.lwjgl.glfw.Callbacks.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryStack.*;
import static org.lwjgl.system.MemoryUtil.*;

public class Window {

    // Дескриптор («номерок») окна
    private long handle;

    public void run() {
        System.out.println("Hello LWJGL " + Version.getVersion() + "!");

        init();
        loop();

        // Освободить обработчики окна и уничтожить окно
        glfwFreeCallbacks(handle);
        glfwDestroyWindow(handle);

        // Остановить GLFW и освободить обработчик ошибок
        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }

    private void init() {
        // Настроить обработчик ошибок. Стандартная реализация
        // печатает сообщение об ошибке в System.err.
        GLFWErrorCallback.createPrint(System.err).set();

        // Инициализировать GLFW. Большинство функций GLFW не работает до этого вызова.
        if ( !glfwInit() )
            throw new IllegalStateException("Unable to initialize GLFW");

        // Настроить GLFW
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE); // окно останется скрытым после создания
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE); // размер окна можно будет менять
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 6);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);

        // Создать окно
        handle = glfwCreateWindow(1600, 900, "Monospace", NULL, NULL);
        if ( handle == NULL )
            throw new RuntimeException("Failed to create the GLFW window");

        // Настроить обработчик клавиш. Он вызывается при каждом нажатии,
        // повторе (удержании) и отпускании клавиши.
        glfwSetKeyCallback(
                handle, (window, key, scancode, action, mods) -> {
            if ( key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE )
                glfwSetWindowShouldClose(window, true); // Мы обнаружим это в цикле отрисовки
        });

        // Взять стек потока и открыть в нём новый кадр
        try ( MemoryStack stack = stackPush() ) {
            IntBuffer pWidth = stack.mallocInt(1); // int* (в C это был бы указатель на int)
            IntBuffer pHeight = stack.mallocInt(1); // int*

            // Получить размер окна, переданный в glfwCreateWindow
            glfwGetWindowSize(handle, pWidth, pHeight);

            // Получить разрешение основного монитора
            GLFWVidMode vidmode = glfwGetVideoMode(glfwGetPrimaryMonitor());

            // Поставить окно по центру
            glfwSetWindowPos(
                    handle,
                    (vidmode.width() - pWidth.get(0)) / 2,
                    (vidmode.height() - pHeight.get(0)) / 2
            );
        } // кадр стека закрывается (освобождается) автоматически

        // Сделать контекст OpenGL текущим
        glfwMakeContextCurrent(handle);
        // Включить вертикальную синхронизацию
        glfwSwapInterval(1);

        // Сделать окно видимым
        glfwShowWindow(handle);
    }

    private void loop() {
        // Эта строка критична для взаимодействия LWJGL с контекстом OpenGL,
        // созданным GLFW (или любым контекстом, которым управляют снаружи).
        // LWJGL определяет контекст, текущий в этом потоке,
        // создаёт объект GLCapabilities и делает
        // привязки OpenGL доступными для использования.
        GL.createCapabilities();

        System.out.println("OpenGL: " + glGetString(GL_VERSION));
        System.out.println("Видеокарта: " + glGetString(GL_RENDERER));

        // Задать цвет очистки
        glClearColor(0.067f, 0.067f, 0.106f, 0.0f);

        // Крутить цикл отрисовки, пока пользователь не попытался закрыть
        // окно или не нажал Esc.
        while ( !glfwWindowShouldClose(handle) ) {
            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT); // очистить буфер кадра

            glfwSwapBuffers(handle); // поменять местами цветовые буферы

            // Опросить события окна. Обработчик клавиш, объявленный выше,
            // вызывается только во время этого вызова.
            glfwPollEvents();
        }
    }
}