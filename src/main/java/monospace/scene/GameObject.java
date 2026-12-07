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
    // Может ли объект быть источником света. Для чанков мира выключено:
    // светящийся материал блока не должен превращать в лампу весь чанк.
    private boolean emitsLight = true;
    // Яркость объекта: 1 — обычная, 0 — полностью тёмный. Нужна для плавного
    // появления чанков; меняется без пересборки материала.
    private float tint = 1.0f;
    // Смешивание с белым: 1 — объект полностью в тумане, 0 — обычный.
    // Так чанк появляется из белой дымки, а не из темноты.
    private float whiten;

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

    public boolean emitsLight() {
        return emitsLight;
    }

    public GameObject setEmitsLight(boolean emitsLight) {
        this.emitsLight = emitsLight;
        return this;
    }

    public float tint() {
        return tint;
    }

    public GameObject setTint(float tint) {
        this.tint = Math.max(0.0f, Math.min(1.0f, tint));
        return this;
    }

    public float whiten() {
        return whiten;
    }

    public GameObject setWhiten(float whiten) {
        this.whiten = Math.max(0.0f, Math.min(1.0f, whiten));
        return this;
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
