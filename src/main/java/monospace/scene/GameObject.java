package monospace.scene;

import org.joml.Matrix4fc;

import monospace.gfx.Material;
import monospace.gfx.Mesh;

import java.util.ArrayList;
import java.util.List;

/**
 * Объект сцены: связывает трансформацию, сетку и материал.
 * Может не иметь сетки (пустой объект — группа или источник света).
 * Иерархия строится через addChild / parent.
 */
public class GameObject {
    private final String name;
    private final Transform transform;

    private Mesh mesh;         // может быть null
    private Material material; // может быть null

    private GameObject parent;
    private final List<GameObject> children = new ArrayList<>();

    private boolean visible = true;

    public GameObject(String name) {
        this.name = name;
        this.transform = new Transform(this);
    }

    public String name() {
        return name;
    }

    public Transform transform() {
        return transform;
    }

    public Matrix4fc worldMatrix() {
        return transform.worldMatrix();
    }

    public Mesh mesh() {
        return mesh;
    }

    public GameObject setMesh(Mesh mesh) {
        this.mesh = mesh;
        return this;
    }

    public Material material() {
        return material;
    }

    public GameObject setMaterial(Material material) {
        this.material = material;
        return this;
    }

    public boolean visible() {
        return visible;
    }

    public GameObject setVisible(boolean visible) {
        this.visible = visible;
        return this;
    }

    public GameObject parent() {
        return parent;
    }

    public List<GameObject> children() {
        return children;
    }

    // Делает child дочерним объектом: его мировая матрица теперь зависит от this.
    public void addChild(GameObject child) {
        if (child.parent != null) {
            child.parent.children.remove(child);
        }
        child.parent = this;
        children.add(child);
    }
}
