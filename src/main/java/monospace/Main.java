package monospace;

import monospace.app.Window;

import java.io.IOException;

/**
 * Точка входа: создаёт окно и запускает главный цикл движка.
 */
public class Main {
    void main() throws IOException {
        new Window().run();
    }
}
