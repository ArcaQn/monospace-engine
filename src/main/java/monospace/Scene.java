package monospace;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Сцена: хранит корневые объекты и их иерархию.
 */
public class Scene {
    private final List<GameObject> rootObjects = new ArrayList<>();

    public void add(GameObject object) {
        rootObjects.add(object);
    }

    public boolean remove(GameObject object) {
        return rootObjects.remove(object);
    }

    public List<GameObject> rootObjects() {
        return rootObjects;
    }

    // Поиск объекта по имени во всей иерархии.
    public GameObject find(String name) {
        for (GameObject root : rootObjects) {
            GameObject found = findIn(root, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private GameObject findIn(GameObject object, String name) {
        if (object.name().equals(name)) {
            return object;
        }
        for (GameObject child : object.children()) {
            GameObject found = findIn(child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    // Обход всех объектов (корни и все потомки) в глубину.
    public void forEach(Consumer<GameObject> action) {
        for (GameObject root : rootObjects) {
            visit(root, action);
        }
    }

    private void visit(GameObject object, Consumer<GameObject> action) {
        action.accept(object);
        for (GameObject child : object.children()) {
            visit(child, action);
        }
    }

    // Освобождает ресурсы OpenGL всех объектов (сетки и текстуры).
    public void destroy() {
        forEach(object -> {
            if (object.mesh() != null) {
                object.mesh().destroy();
            }
            if (object.material() != null) {
                object.material().destroy();
            }
        });
    }
}
