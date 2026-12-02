package monospace;

import org.lwjgl.PointerBuffer;
import org.lwjgl.assimp.AIColor4D;
import org.lwjgl.assimp.AIFace;
import org.lwjgl.assimp.AIMaterial;
import org.lwjgl.assimp.AIMesh;
import org.lwjgl.assimp.AIScene;
import org.lwjgl.assimp.AIString;
import org.lwjgl.assimp.AITexture;
import org.lwjgl.assimp.AIVector3D;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.lwjgl.assimp.Assimp.aiGetErrorString;
import static org.lwjgl.assimp.Assimp.aiGetMaterialColor;
import static org.lwjgl.assimp.Assimp.aiGetMaterialFloatArray;
import static org.lwjgl.assimp.Assimp.aiGetMaterialTexture;
import static org.lwjgl.assimp.Assimp.aiImportFile;
import static org.lwjgl.assimp.Assimp.aiProcess_FlipUVs;
import static org.lwjgl.assimp.Assimp.aiProcess_GenSmoothNormals;
import static org.lwjgl.assimp.Assimp.aiProcess_JoinIdenticalVertices;
import static org.lwjgl.assimp.Assimp.aiProcess_Triangulate;
import static org.lwjgl.assimp.Assimp.aiReleaseImport;
import static org.lwjgl.assimp.Assimp.aiReturn_SUCCESS;
import static org.lwjgl.assimp.Assimp.aiTextureType_DIFFUSE;
import static org.lwjgl.assimp.Assimp.aiTextureType_NONE;

/**
 * Загрузчик 3D-моделей через Assimp (поддерживает GLB/glTF, OBJ, FBX и другие).
 * Преобразует импортированные данные в MeshData и Material, чтобы модели
 * встраивались в Scene как обычные объекты.
 */
public class ModelLoader {

    // Триангуляция обязательна: рендерим треугольниками. FlipUVs переводит UV из
    // соглашения glTF (начало сверху) в соглашение OpenGL (начало снизу).
    // GenSmoothNormals добавляет нормали, если их нет в файле.
    private static final int FLAGS =
            aiProcess_Triangulate | aiProcess_FlipUVs | aiProcess_JoinIdenticalVertices | aiProcess_GenSmoothNormals;

    // Расширения файлов, которые Assimp умеет импортировать.
    private static final List<String> SUPPORTED_EXTENSIONS =
            List.of(".glb", ".gltf", ".obj", ".fbx", ".dae", ".stl", ".ply", ".3ds", ".blend");

    private ModelLoader() {
    }

    // Проверяет по расширению, может ли загрузчик прочитать этот файл.
    public static boolean isSupported(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot >= 0 && SUPPORTED_EXTENSIONS.contains(name.substring(dot).toLowerCase());
    }

    // Минимальные/максимальные координаты всех вершин модели (для диагностики масштаба).
    private static float[] modelBounds(Model model) {
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (MeshData data : model.meshes) {
            for (int i = 0; i < data.positions.length; i += 3) {
                float x = data.positions[i], y = data.positions[i + 1], z = data.positions[i + 2];
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            }
        }
        return new float[] {minX, minY, minZ, maxX, maxY, maxZ};
    }

    public static Model load(String path) {
        Path modelPath = Paths.get(path).toAbsolutePath().normalize();

        AIScene scene = aiImportFile(modelPath.toString(), FLAGS);
        if (scene == null) {
            throw new IllegalStateException("Failed to load model " + path + ": " + aiGetErrorString());
        }

        try {
            Model model = new Model();
            loadMaterials(scene, model, modelPath);
            loadMeshes(scene, model);
            System.out.println("Model loaded: " + modelPath.getFileName()
                    + " (" + model.meshes.size() + " meshes, " + model.materials.size() + " materials)");
            return model;
        } finally {
            aiReleaseImport(scene);
        }
    }

    private static void loadMaterials(AIScene scene, Model model, Path modelPath) {
        PointerBuffer materials = scene.mMaterials();
        for (int i = 0; i < scene.mNumMaterials(); i++) {
            AIMaterial aiMaterial = AIMaterial.create(materials.get(i));
            model.materials.add(buildMaterial(aiMaterial, scene, modelPath));
        }
    }

    private static Material buildMaterial(AIMaterial aiMaterial, AIScene scene, Path modelPath) {
        Material material = new Material();

        try (MemoryStack stack = MemoryStack.stackPush()) {
            // Диффузный цвет (используется, если у материала нет текстуры).
            AIColor4D diffuse = AIColor4D.calloc(stack);
            if (aiGetMaterialColor(aiMaterial, stack.UTF8("$clr.diffuse"), aiTextureType_NONE, 0, diffuse) == aiReturn_SUCCESS) {
                material.setColor(diffuse.r(), diffuse.g(), diffuse.b());
            }

            // Излучение: цвет и отдельная интенсивность (glTF хранит их раздельно).
            AIColor4D emissive = AIColor4D.calloc(stack);
            if (aiGetMaterialColor(aiMaterial, stack.UTF8("$clr.emissive"), aiTextureType_NONE, 0, emissive) == aiReturn_SUCCESS) {
                float intensity = 1.0f;
                FloatBuffer intensityBuf = stack.mallocFloat(1);
                IntBuffer maxBuf = stack.mallocInt(1);
                maxBuf.put(0, 1); // вход для Assimp: размер буфера значений (1)
                if (aiGetMaterialFloatArray(aiMaterial, stack.UTF8("$mat.emissiveIntensity"),
                        aiTextureType_NONE, 0, intensityBuf, maxBuf) == aiReturn_SUCCESS) {
                    intensity = intensityBuf.get(0);
                }
                material.setEmissive(emissive.r(), emissive.g(), emissive.b(), intensity);
            }

            // Блик: цвет (Ks) и блеск (Ns) для модели Блинна—Фонга.
            AIColor4D specular = AIColor4D.calloc(stack);
            if (aiGetMaterialColor(aiMaterial, stack.UTF8("$clr.specular"), aiTextureType_NONE, 0, specular) == aiReturn_SUCCESS) {
                material.setSpecular(specular.r(), specular.g(), specular.b());
            }
            FloatBuffer shininessBuf = stack.mallocFloat(1);
            IntBuffer shininessMax = stack.mallocInt(1);
            shininessMax.put(0, 1);
            if (aiGetMaterialFloatArray(aiMaterial, stack.UTF8("$mat.shininess"),
                    aiTextureType_NONE, 0, shininessBuf, shininessMax) == aiReturn_SUCCESS) {
                material.setShininess(shininessBuf.get(0));
            }
        }

        // Текстура: путь либо к файлу рядом с моделью, либо к встроенной
        // текстуре GLB (строка вида "*0" — индекс в scene.mTextures).
        Texture texture = loadDiffuseTexture(aiMaterial, scene, modelPath);
        if (texture != null) {
            material.setTexture(texture);
        }

        return material;
    }

    private static Texture loadDiffuseTexture(AIMaterial aiMaterial, AIScene scene, Path modelPath) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            AIString path = AIString.calloc(stack);
            if (aiGetMaterialTexture(aiMaterial, aiTextureType_DIFFUSE, 0, path,
                    (int[]) null, (int[]) null, (float[]) null,
                    (int[]) null, (int[]) null, (int[]) null) != aiReturn_SUCCESS) {
                return null;
            }

            String texturePath = path.dataString();
            if (texturePath == null || texturePath.isEmpty()) {
                return null;
            }

            // "*N" — встроенная текстура GLB: берём байты из scene.mTextures.
            if (texturePath.startsWith("*")) {
                int index = Integer.parseInt(texturePath.substring(1));
                PointerBuffer textures = scene.mTextures();
                if (textures == null || index >= textures.limit()) {
                    return null;
                }
                AITexture aiTexture = AITexture.create(textures.get(index));
                // mHeight == 0 — сжатые байты (PNG/JPG); pcDataCompressed отдаёт их
                // как ByteBuffer размером mWidth. Иначе — сырые пиксели, их пока не берём.
                if (aiTexture.mHeight() != 0) {
                    return null;
                }
                ByteBuffer data = aiTexture.pcDataCompressed();
                if (data == null) {
                    return null;
                }
                byte[] bytes = new byte[data.remaining()];
                data.duplicate().get(bytes);
                return Texture.fromMemory(bytes);
            }

            // Внешний файл: путь относительно папки с моделью.
            try {
                Path resolved = modelPath.getParent().resolve(texturePath).normalize();
                return Texture.fromMemory(Files.readAllBytes(resolved));
            } catch (Exception e) {
                System.err.println("Failed to load texture " + texturePath + ": " + e.getMessage());
                return null;
            }
        }
    }

    private static void loadMeshes(AIScene scene, Model model) {
        PointerBuffer meshes = scene.mMeshes();
        for (int i = 0; i < scene.mNumMeshes(); i++) {
            AIMesh aiMesh = AIMesh.create(meshes.get(i));
            model.meshes.add(extractMeshData(aiMesh));
            model.meshMaterialIndices.add(aiMesh.mMaterialIndex());
        }
    }

    private static MeshData extractMeshData(AIMesh aiMesh) {
        int vertexCount = aiMesh.mNumVertices();
        AIVector3D.Buffer positions = aiMesh.mVertices();

        float[] rawPos = new float[vertexCount * 3];
        for (int i = 0; i < vertexCount; i++) {
            AIVector3D v = positions.get(i);
            rawPos[i * 3] = v.x();
            rawPos[i * 3 + 1] = v.y();
            rawPos[i * 3 + 2] = v.z();
        }

        // Сырые UV (первый набор).
        float[] rawUv = null;
        AIVector3D.Buffer uvs = aiMesh.mTextureCoords(0);
        if (uvs != null) {
            rawUv = new float[vertexCount * 2];
            for (int i = 0; i < vertexCount; i++) {
                AIVector3D uv = uvs.get(i);
                rawUv[i * 2] = uv.x();
                rawUv[i * 2 + 1] = uv.y();
            }
        }

        // Индексы: после триангуляции каждая грань — треугольник из трёх индексов.
        AIFace.Buffer faces = aiMesh.mFaces();
        int faceCount = aiMesh.mNumFaces();
        int[] rawIndices = new int[faceCount * 3];
        for (int f = 0; f < faceCount; f++) {
            IntBuffer fi = faces.get(f).mIndices();
            rawIndices[f * 3] = fi.get(0);
            rawIndices[f * 3 + 1] = fi.get(1);
            rawIndices[f * 3 + 2] = fi.get(2);
        }

        // Склеиваем вершины по позиции: иначе у моделей с «расколотыми» по граням
        // вершинами нельзя получить плавное освещение. UV берём от первого вхождения.
        Map<String, Integer> weld = new HashMap<>();
        java.util.List<Float> weldedPos = new java.util.ArrayList<>();
        java.util.List<Float> weldedUv = new java.util.ArrayList<>();
        int[] remapped = new int[rawIndices.length];
        for (int i = 0; i < rawIndices.length; i++) {
            int old = rawIndices[i];
            float x = rawPos[old * 3], y = rawPos[old * 3 + 1], z = rawPos[old * 3 + 2];
            String key = String.format(Locale.ROOT, "%.4f,%.4f,%.4f", x, y, z);
            Integer idx = weld.get(key);
            if (idx == null) {
                idx = weldedPos.size() / 3;
                weld.put(key, idx);
                weldedPos.add(x);
                weldedPos.add(y);
                weldedPos.add(z);
                if (rawUv != null) {
                    weldedUv.add(rawUv[old * 2]);
                    weldedUv.add(rawUv[old * 2 + 1]);
                }
            }
            remapped[i] = idx;
        }

        float[] posArray = toFloatArray(weldedPos);
        float[] uvArray = rawUv != null ? toFloatArray(weldedUv) : null;
        // Сглаженные нормали по склеенным вершинам.
        float[] normalArray = computeSmoothNormals(posArray, remapped);

        return new MeshData(posArray, normalArray, uvArray, remapped);
    }

    private static float[] toFloatArray(java.util.List<Float> list) {
        float[] arr = new float[list.size()];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = list.get(i);
        }
        return arr;
    }

    // Усредняет нормали граней по вершинам — получаются плавные (сглаженные) нормали.
    private static float[] computeSmoothNormals(float[] positions, int[] indices) {
        float[] normals = new float[positions.length];
        for (int i = 0; i < indices.length; i += 3) {
            int i0 = indices[i], i1 = indices[i + 1], i2 = indices[i + 2];
            float ax = positions[i0 * 3], ay = positions[i0 * 3 + 1], az = positions[i0 * 3 + 2];
            float bx = positions[i1 * 3], by = positions[i1 * 3 + 1], bz = positions[i1 * 3 + 2];
            float cx = positions[i2 * 3], cy = positions[i2 * 3 + 1], cz = positions[i2 * 3 + 2];
            float ux = bx - ax, uy = by - ay, uz = bz - az;
            float vx = cx - ax, vy = cy - ay, vz = cz - az;
            // Нормаль грани = векторное произведение рёбер (u × v).
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            normals[i0 * 3] += nx; normals[i0 * 3 + 1] += ny; normals[i0 * 3 + 2] += nz;
            normals[i1 * 3] += nx; normals[i1 * 3 + 1] += ny; normals[i1 * 3 + 2] += nz;
            normals[i2 * 3] += nx; normals[i2 * 3 + 1] += ny; normals[i2 * 3 + 2] += nz;
        }
        for (int i = 0; i < normals.length; i += 3) {
            float nx = normals[i], ny = normals[i + 1], nz = normals[i + 2];
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 1e-8f) {
                normals[i] = nx / len;
                normals[i + 1] = ny / len;
                normals[i + 2] = nz / len;
            }
        }
        return normals;
    }
}
