package monospace.scene;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Трансформация объекта: положение, поворот (кватернион) и масштаб.
 * Локальная матрица пересчитывается только при изменении. Мировая матрица
 * учитывает цепочку родителей, поэтому объекты можно вкладывать друг в друга.
 */
public class Transform {
    private final GameObject owner;

    private final Vector3f position = new Vector3f();
    private final Quaternionf rotation = new Quaternionf();
    private final Vector3f scale = new Vector3f(1.0f, 1.0f, 1.0f);

    private final Matrix4f localMatrix = new Matrix4f();
    private final Matrix4f worldMatrix = new Matrix4f();
    private boolean localDirty = true;

    public Transform(GameObject owner) {
        this.owner = owner;
    }

    public Vector3f position() {
        return position;
    }

    public Transform setPosition(float x, float y, float z) {
        position.set(x, y, z);
        localDirty = true;
        return this;
    }

    public Transform translate(float x, float y, float z) {
        position.add(x, y, z);
        localDirty = true;
        return this;
    }

    public Quaternionf rotation() {
        return rotation;
    }

    // Поворот из углов Эйлера (радианы, порядок XYZ). Для плавного вращения
    // удобнее менять кватернион напрямую — тогда нет gimbal-lock.
    public Transform setRotationXYZ(float x, float y, float z) {
        rotation.rotationXYZ(x, y, z);
        localDirty = true;
        return this;
    }

    public Transform rotateY(float radians) {
        rotation.rotateY(radians);
        localDirty = true;
        return this;
    }

    public Transform setScale(float x, float y, float z) {
        scale.set(x, y, z);
        localDirty = true;
        return this;
    }

    public Matrix4fc localMatrix() {
        if (localDirty) {
            localMatrix.translationRotateScale(position, rotation, scale);
            localDirty = false;
        }
        return localMatrix;
    }

    public Matrix4fc worldMatrix() {
        worldMatrix.set(localMatrix());
        GameObject parent = owner.parent();
        if (parent != null) {
            // world = parentWorld * local — дочерний объект наследует трансформацию родителя.
            parent.worldMatrix().mul(worldMatrix, worldMatrix);
        }
        return worldMatrix;
    }
}
