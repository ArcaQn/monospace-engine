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
import java.util.List;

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

        float[] posArray = new float[vertexCount * 3];
        for (int i = 0; i < vertexCount; i++) {
            AIVector3D v = positions.get(i);
            posArray[i * 3] = v.x();
            posArray[i * 3 + 1] = v.y();
            posArray[i * 3 + 2] = v.z();
        }

        float[] normalArray = null;
        AIVector3D.Buffer normals = aiMesh.mNormals();
        if (normals != null) {
            normalArray = new float[vertexCount * 3];
            for (int i = 0; i < vertexCount; i++) {
                AIVector3D n = normals.get(i);
                normalArray[i * 3] = n.x();
                normalArray[i * 3 + 1] = n.y();
                normalArray[i * 3 + 2] = n.z();
            }
        }

        // UV: используем первый набор текстурных координат.
        float[] uvArray = null;
        AIVector3D.Buffer uvs = aiMesh.mTextureCoords(0);
        if (uvs != null) {
            uvArray = new float[vertexCount * 2];
            for (int i = 0; i < vertexCount; i++) {
                AIVector3D uv = uvs.get(i);
                uvArray[i * 2] = uv.x();
                uvArray[i * 2 + 1] = uv.y();
            }
        }

        // Индексы: после триангуляции каждая грань — треугольник из трёх индексов.
        AIFace.Buffer faces = aiMesh.mFaces();
        int[] indices = new int[aiMesh.mNumFaces() * 3];
        for (int f = 0; f < aiMesh.mNumFaces(); f++) {
            IntBuffer faceIndices = faces.get(f).mIndices();
            indices[f * 3] = faceIndices.get(0);
            indices[f * 3 + 1] = faceIndices.get(1);
            indices[f * 3 + 2] = faceIndices.get(2);
        }

        return new MeshData(posArray, normalArray, uvArray, indices);
    }
}
