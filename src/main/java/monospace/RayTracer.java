package monospace;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Трассировка лучей на GPU (compute-шейдер) — дополнительный режим разработчика (F3).
 * Собирает треугольники сцены в SSBO и для каждого пикселя пускает луч:
 * пересечение с треугольниками (Мёллер — Трумбор), Блинн—Фонг, жёсткие тени
 * и отражения с несколькими отскоками. Результат пишется в текстуру.
 */
public class RayTracer {
    // Трассируем один луч на блок rtScale x rtScale пикселей окна.
    // Меньше = выше разрешение (но медленнее). Меняется через -Dmonospace.rtScale=...
    private final int rtScale = Math.max(1, Integer.parseInt(System.getProperty("monospace.rtScale", "1")));

    private final Shader computeShader;
    private final int trianglesSsbo;
    private final int materialsSsbo;
    private final int lightsSsbo;

    private int outputTexture;
    private int width;
    private int height;

    // Вспомогательные объекты, чтобы не выделять память в каждом кадре.
    private final Matrix4f world = new Matrix4f();
    private final Matrix4f invViewProj = new Matrix4f();
    private final Vector3f tmp = new Vector3f();

    public RayTracer() throws IOException {
        computeShader = Shader.compute("/shaders/raytrace.comp");
        trianglesSsbo = GL15.glGenBuffers();
        materialsSsbo = GL15.glGenBuffers();
        lightsSsbo = GL15.glGenBuffers();
    }

    // Пересоздаёт выходную текстуру под новое разрешение окна.
    public void resize(int windowWidth, int windowHeight) {
        int w = Math.max(1, windowWidth / rtScale);
        int h = Math.max(1, windowHeight / rtScale);
        if (w == width && h == height && outputTexture != 0) {
            return;
        }
        width = w;
        height = h;

        if (outputTexture != 0) {
            GL11.glDeleteTextures(outputTexture);
        }
        outputTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, outputTexture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, width, height, 0,
                GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        // NEAREST при увеличении — чтобы низкоразрешительная трассировка выглядела
        // чётко («пикселизировано»), а не мыльно.
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    public int outputTexture() {
        return outputTexture;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public void render(Scene scene, Camera camera) {
        float[][] collected = collect(scene);
        upload(trianglesSsbo, collected[0]);
        upload(materialsSsbo, collected[1]);
        upload(lightsSsbo, collected[2]);

        computeShader.bind();
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, trianglesSsbo);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 1, materialsSsbo);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 2, lightsSsbo);
        GL42.glBindImageTexture(3, outputTexture, 0, false, 0, GL30.GL_WRITE_ONLY, GL30.GL_RGBA32F);

        computeShader.setInt("uTriangleCount", collected[0].length / 16);
        computeShader.setInt("uLightCount", collected[2].length / 8);
        computeShader.setVector3f("uCameraPos", camera.position());
        computeShader.setVector3f("uAmbient", scene.ambient());
        computeShader.setIvec2("uResolution", width, height);

        // Обратная (Projection * View) превращает пиксель NDC в точку дальней плоскости.
        invViewProj.set(camera.projectionMatrix()).mul(camera.viewMatrix()).invert();
        computeShader.setMatrix4("uInvViewProj", invViewProj);

        GL43.glDispatchCompute((width + 7) / 8, (height + 7) / 8, 1);
        GL42.glMemoryBarrier(GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
        computeShader.unbind();

        // Мипмапы нужны ASCII-режиму для усреднения яркости по ячейкам.
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, outputTexture);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    public void cleanup() {
        computeShader.cleanup();
        GL15.glDeleteBuffers(trianglesSsbo);
        GL15.glDeleteBuffers(materialsSsbo);
        GL15.glDeleteBuffers(lightsSsbo);
        if (outputTexture != 0) {
            GL11.glDeleteTextures(outputTexture);
            outputTexture = 0;
        }
    }

    // Собирает треугольники, материалы и источники света в плоские float-массивы.
    private float[][] collect(Scene scene) {
        List<GameObject> objects = new ArrayList<>();
        scene.forEach(objects::add);

        Map<Material, Integer> materialIndices = new IdentityHashMap<>();
        List<Material> materialList = new ArrayList<>();

        int triangleCount = 0;
        for (GameObject o : objects) {
            if (o.mesh() != null && o.mesh().meshData().indices != null) {
                triangleCount += o.mesh().meshData().indices.length / 3;
            }
        }

        float[] triangles = new float[triangleCount * 16];
        int tri = 0;
        for (GameObject o : objects) {
            Mesh mesh = o.mesh();
            if (mesh == null || o.material() == null) {
                continue;
            }
            MeshData data = mesh.meshData();
            if (data.indices == null) {
                continue;
            }
            int matIdx = materialIndex(materialList, materialIndices, o.material());
            world.set(o.worldMatrix());
            for (int i = 0; i < data.indices.length; i += 3) {
                writeVertex(triangles, tri, 0, data, data.indices[i], world, 0.0f);
                writeVertex(triangles, tri, 1, data, data.indices[i + 1], world, 0.0f);
                writeVertex(triangles, tri, 2, data, data.indices[i + 2], world, matIdx);
                writeBoundingSphere(triangles, tri);
                tri += 16;
            }
        }

        float[] materials = new float[materialList.size() * 8];
        for (int i = 0; i < materialList.size(); i++) {
            Material m = materialList.get(i);
            int b = i * 8;
            materials[b] = m.color().x;
            materials[b + 1] = m.color().y;
            materials[b + 2] = m.color().z;
            materials[b + 3] = m.shininess();
            materials[b + 4] = m.emissiveColor().x;
            materials[b + 5] = m.emissiveColor().y;
            materials[b + 6] = m.emissiveColor().z;
            materials[b + 7] = m.emissiveIntensity();
        }

        // Источники света: явные лампы + светящиеся объекты.
        List<Light> lightList = new ArrayList<>(scene.lights());
        for (GameObject o : objects) {
            Material m = o.material();
            if (m != null && m.emissiveIntensity() > 0.0f) {
                Light light = new Light();
                o.worldMatrix().getTranslation(light.position);
                light.color.set(m.emissiveColor());
                light.intensity = m.emissiveIntensity();
                lightList.add(light);
            }
        }
        float[] lights = new float[lightList.size() * 8];
        for (int i = 0; i < lightList.size(); i++) {
            Light l = lightList.get(i);
            int b = i * 8;
            lights[b] = l.position.x;
            lights[b + 1] = l.position.y;
            lights[b + 2] = l.position.z;
            lights[b + 3] = l.intensity;
            lights[b + 4] = l.color.x;
            lights[b + 5] = l.color.y;
            lights[b + 6] = l.color.z;
            lights[b + 7] = 0.0f;
        }

        return new float[][] {triangles, materials, lights};
    }

    private int materialIndex(List<Material> list, Map<Material, Integer> map, Material material) {
        Integer index = map.get(material);
        if (index == null) {
            index = list.size();
            list.add(material);
            map.put(material, index);
        }
        return index;
    }

    private void writeVertex(float[] triangles, int triBase, int slot, MeshData data, int vertexIndex, Matrix4f world, float w) {
        int vi = vertexIndex * 3;
        tmp.set(data.positions[vi], data.positions[vi + 1], data.positions[vi + 2]);
        world.transformPosition(tmp);
        int b = triBase + slot * 4;
        triangles[b] = tmp.x;
        triangles[b + 1] = tmp.y;
        triangles[b + 2] = tmp.z;
        triangles[b + 3] = w;
    }

    // Описанная сфера треугольника (центр + радиус) — для быстрой отбраковки лучей в шейдере.
    private void writeBoundingSphere(float[] triangles, int tri) {
        float cx = (triangles[tri] + triangles[tri + 4] + triangles[tri + 8]) / 3.0f;
        float cy = (triangles[tri + 1] + triangles[tri + 5] + triangles[tri + 9]) / 3.0f;
        float cz = (triangles[tri + 2] + triangles[tri + 6] + triangles[tri + 10]) / 3.0f;
        float radius = 0.0f;
        for (int k = 0; k < 3; k++) {
            float dx = triangles[tri + k * 4] - cx;
            float dy = triangles[tri + k * 4 + 1] - cy;
            float dz = triangles[tri + k * 4 + 2] - cz;
            radius = Math.max(radius, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        triangles[tri + 12] = cx;
        triangles[tri + 13] = cy;
        triangles[tri + 14] = cz;
        triangles[tri + 15] = radius;
    }

    private void upload(int ssbo, float[] data) {
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, ssbo);
        if (data.length == 0) {
            // Пустой SSBO: выделяем минимум, чтобы драйвер не жаловался.
            GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, 16L, GL15.GL_DYNAMIC_DRAW);
        } else {
            GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, data, GL15.GL_DYNAMIC_DRAW);
        }
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
    }
}
