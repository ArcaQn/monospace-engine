package monospace.scene;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Сцена: хранит корневые объекты, их иерархию и источники света.
 */
public class Scene {
    private final List<GameObject> rootObjects = new ArrayList<>();
    private final List<Light> lights = new ArrayList<>();
    private final Vector3f ambient = new Vector3f(0.15f, 0.15f, 0.18f);
    // Версия меняется при добавлении/удалении объектов. Рендерер использует
    // её, чтобы не перестраивать карту теней каждый кадр.
    private long version;
    // Направленный свет («солнце») — источник теней. Всегда есть в сцене.
    private final DirectionalLight sun = new DirectionalLight();

    public void add(GameObject object) {
        rootObjects.add(object);
        version++;
    }

    public boolean remove(GameObject object) {
        boolean removed = rootObjects.remove(object);
        if (removed) {
            version++;
        }
        return removed;
    }

    public long version() {
        return version;
    }

    public List<GameObject> rootObjects() {
        return rootObjects;
    }

    // Явные источники света (помимо светящихся объектов).
    public List<Light> lights() {
        return lights;
    }

    public DirectionalLight sun() {
        return sun;
    }

    public void add(Light light) {
        lights.add(light);
        version++;
    }

    public Vector3f ambient() {
        return ambient;
    }

    public void setAmbient(float r, float g, float b) {
        ambient.set(r, g, b);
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

    // Освобождает меши объектов. Материалы блоков общие для всех миров,
    // поэтому ими владеет отдельный реестр, а не сцена.
    public void destroy() {
        forEach(object -> {
            if (object.mesh() != null) {
                object.mesh().destroy();
            }
        });
    }
}
