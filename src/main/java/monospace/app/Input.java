package monospace.app;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_LAST;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LAST;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RELEASE;

/**
 * Состояние клавиатуры и мыши.
 *
 * GLFW присылает события в колбэках, а игровой цикл каждый кадр спрашивает
 * «зажата ли клавиша». Этот класс — единственное место, где хранится такое
 * состояние, чтобы окно не обрастало массивами флагов и десятком полей.
 */
final class Input {

    private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];
    private final boolean[] mouseButtons = new boolean[GLFW_MOUSE_BUTTON_LAST + 1];

    // Перетаскивание ЛКМ нужно только для облёта камеры.
    private boolean dragging;
    private double lastPointerX;
    private double lastPointerY;

    void onKey(int key, int action) {
        if (key < 0 || key > GLFW_KEY_LAST) {
            return;
        }
        if (action == GLFW_PRESS) {
            keys[key] = true;
        } else if (action == GLFW_RELEASE) {
            keys[key] = false;
        }
    }

    void onMouseButton(int button, int action) {
        if (button >= 0 && button <= GLFW_MOUSE_BUTTON_LAST) {
            if (action == GLFW_PRESS) {
                mouseButtons[button] = true;
            } else if (action == GLFW_RELEASE) {
                mouseButtons[button] = false;
            }
        }
        if (button == GLFW_MOUSE_BUTTON_LEFT) {
            dragging = action == GLFW_PRESS;
        }
    }

    // 1, если клавиша зажата, иначе 0: удобно вычитать противоположные клавиши.
    int pressed(int key) {
        return keys[key] ? 1 : 0;
    }

    boolean mouseDown(int button) {
        return mouseButtons[button];
    }

    boolean dragging() {
        return dragging;
    }

    void stopDragging() {
        dragging = false;
    }

    float pointerDeltaX(double x) {
        return (float) (x - lastPointerX);
    }

    float pointerDeltaY(double y) {
        return (float) (y - lastPointerY);
    }

    // Новая точка отсчёта: иначе после переключения режима курсор «прыгает».
    // Само перетаскивание здесь не сбрасывается — им управляет кнопка мыши.
    void resetPointer(double x, double y) {
        lastPointerX = x;
        lastPointerY = y;
    }
}
