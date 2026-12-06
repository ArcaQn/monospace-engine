package monospace.app;

import monospace.config.EngineConfig;
import monospace.gfx.Material;
import monospace.gfx.Mesh;
import monospace.gfx.MeshData;
import monospace.gfx.Texture;
import monospace.model.Model;
import monospace.model.ModelLoader;
import monospace.scene.GameObject;
import monospace.scene.Light;
import monospace.scene.Scene;
import monospace.world.BlockType;
import monospace.world.World;
import monospace.world.WorldGenerator;
import monospace.world.WorldMesher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Собирает демонстрационную сцену: модели из каталога, пол, светящийся куб и свет.
 * Отдельный класс, чтобы окно не знало, из чего состоит сцена.
 */
public final class DemoScene {

    // Зазор между моделями в ряду (в мировых единицах).
    private static final float MODEL_GAP = 2.0f;

    private DemoScene() {
    }

    public static void build(Scene scene, EngineConfig config) {
        setUpLighting(scene, config);

        // Мир генерируется до объектов: их нужно поставить на его поверхность.
        World world = WorldGenerator.generate(config.worldSeed, config.worldSizeX, config.worldSizeZ,
                config.worldMaxHeight, config.worldAmplitude, config.worldFrequency,
                config.worldSurfaceOffsetY);
        System.out.println("World generated: seed=" + world.seed()
                + ", size=" + world.sizeX() + "x" + world.sizeZ()
                + ", blocks=" + world.blockCount());
        int worldVertices = addWorldToScene(scene, world);
        System.out.println("World mesh: " + worldVertices + " vertices");

        List<LoadedModel> models = loadAllModels(findModelFiles(config));
        if (models.isEmpty()) {
            // Моделей нет — показываем куб, чтобы программа работала и без файлов.
            addPlaceholderCube(scene, world);
        } else {
            layoutModels(scene, models, world);
        }

        addEmissiveCube(scene, world);
    }

    // Из блоков мира собираются отдельные объекты — по одному на тип блока,
    // потому что материал в сцене один на объект. Возвращает число вершин.
    private static int addWorldToScene(Scene scene, World world) {
        Map<BlockType, MeshData> meshes = WorldMesher.build(world);
        int vertices = 0;
        for (Map.Entry<BlockType, MeshData> entry : meshes.entrySet()) {
            BlockType type = entry.getKey();
            GameObject object = new GameObject("world_" + type.name().toLowerCase());
            object.setMesh(new Mesh(entry.getValue()));
            object.setMaterial(new Material().setColor(type.red(), type.green(), type.blue()));
            scene.add(object);
            vertices += entry.getValue().positions.length / 3;
        }
        return vertices;
    }

    private static void addPlaceholderCube(Scene scene, World world) {
        GameObject cube = new GameObject("cube");
        cube.setMesh(new Mesh(cubeMeshData()));
        cube.setMaterial(new Material().setTexture(checkerTexture()));
        cube.transform().setPosition(0.0f, world.surfaceY(0.0f, 0.0f) + 0.5f, 0.0f);
        scene.add(cube);
    }

    private static void setUpLighting(Scene scene, EngineConfig config) {
        scene.setAmbient(config.ambientR, config.ambientG, config.ambientB);

        // Две лампы СПЕРЕДИ (со стороны камеры), чтобы видимая часть модели была
        // освещена равномерно, а не «справа ярко, слева чёрное».
        scene.add(new Light(4.0f, 5.0f, 5.0f, 1.0f, 0.98f, 0.95f, 3.0f));
        scene.add(new Light(-4.0f, 3.0f, 5.0f, 0.6f, 0.65f, 1.0f, 1.5f));

        // Солнце задаётся конфигом; оно же единственный источник теней.
        scene.sun().direction.set(config.sunDirX, config.sunDirY, config.sunDirZ);
        scene.sun().color.set(config.sunR, config.sunG, config.sunB);
        scene.sun().intensity = config.sunIntensity;
    }

    // Любой объект может быть источником света: цвет + яркость излучения.
    private static void addEmissiveCube(Scene scene, World world) {
        GameObject emissive = new GameObject("emissive");
        emissive.setMesh(new Mesh(cubeMeshData()));
        emissive.setMaterial(new Material()
                .setColor(1.0f, 0.2f, 0.2f)
                .setEmissive(1.0f, 0.1f, 0.05f, 0.5f));
        emissive.transform()
                .setPosition(0.0f, world.surfaceY(0.0f, 0.0f) + 3.5f, 0.0f)
                .setScale(0.4f, 0.4f, 0.4f);
        scene.add(emissive);
    }

    // --- Работа с моделями ---

    // Находит поддерживаемые файлы моделей в каталоге из конфига, сортирует по имени.
    private static List<Path> findModelFiles(EngineConfig config) {
        Path dir = Paths.get(config.modelsDirectory);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (var files = Files.list(dir)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(ModelLoader::isSupported)
                    .sorted()
                    .toList();
        } catch (IOException e) {
            System.err.println("Failed to scan models directory: " + e.getMessage());
            return List.of();
        }
    }

    // Загружает модели; те, что не удалось прочитать, пропускает с сообщением.
    private static List<LoadedModel> loadAllModels(List<Path> files) {
        List<LoadedModel> loaded = new ArrayList<>();
        for (Path file : files) {
            try {
                loaded.add(new LoadedModel(file.getFileName().toString(), ModelLoader.load(file.toString())));
            } catch (Exception e) {
                System.err.println("Skipping model " + file.getFileName() + ": " + e.getMessage());
            }
        }
        return loaded;
    }

    // Раскладывает модели в ряд по X, центрируя весь ряд в начале координат.
    private static void layoutModels(Scene scene, List<LoadedModel> models, World world) {
        float totalWidth = 0f;
        for (LoadedModel m : models) {
            float[] bounds = boundsX(m.model());
            totalWidth += (bounds[1] - bounds[0]) + MODEL_GAP;
        }
        totalWidth -= MODEL_GAP;

        float cursor = -totalWidth / 2f;
        for (LoadedModel m : models) {
            float[] bounds = boundsX(m.model());
            addModelToScene(scene, m, cursor - bounds[0], world);
            cursor += (bounds[1] - bounds[0]) + MODEL_GAP;
        }
    }

    // Создаёт объекты сцены для всех сеток одной модели и ставит их на рельеф.
    private static void addModelToScene(Scene scene, LoadedModel loaded, float xOffset, World world) {
        Model model = loaded.model();
        float surfaceY = world.surfaceY(xOffset, 0.0f);
        for (int i = 0; i < model.meshes.size(); i++) {
            GameObject object = new GameObject(loaded.name() + "_" + i);
            object.setMesh(new Mesh(model.meshes.get(i)));
            object.setMaterial(model.materials.get(model.meshMaterialIndices.get(i)));
            object.transform().setPosition(xOffset, surfaceY, 0f);
            scene.add(object);
        }
    }

    // Минимальная и максимальная X-координата всех вершин модели.
    private static float[] boundsX(Model model) {
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        for (MeshData data : model.meshes) {
            for (int i = 0; i < data.positions.length; i += 3) {
                float x = data.positions[i];
                min = Math.min(min, x);
                max = Math.max(max, x);
            }
        }
        return min <= max ? new float[] {min, max} : new float[] {0f, 0f};
    }

    // --- Процедурная геометрия и текстуры ---

    // Процедурный куб 1x1x1 с UV и индексами (по 4 вершины на грань,
    // чтобы у каждой грани были свои текстурные координаты).
    private static MeshData cubeMeshData() {
        float[] positions = {
                // передняя грань (z = +0.5)
                -0.5f, -0.5f,  0.5f,   0.5f, -0.5f,  0.5f,   0.5f,  0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,
                // задняя грань (z = -0.5)
                -0.5f, -0.5f, -0.5f,  -0.5f,  0.5f, -0.5f,   0.5f,  0.5f, -0.5f,   0.5f, -0.5f, -0.5f,
                // левая грань (x = -0.5)
                -0.5f, -0.5f, -0.5f,  -0.5f, -0.5f,  0.5f,  -0.5f,  0.5f,  0.5f,  -0.5f,  0.5f, -0.5f,
                // правая грань (x = +0.5)
                 0.5f, -0.5f,  0.5f,   0.5f, -0.5f, -0.5f,   0.5f,  0.5f, -0.5f,   0.5f,  0.5f,  0.5f,
                // нижняя грань (y = -0.5)
                -0.5f, -0.5f, -0.5f,   0.5f, -0.5f, -0.5f,   0.5f, -0.5f,  0.5f,  -0.5f, -0.5f,  0.5f,
                // верхняя грань (y = +0.5)
                -0.5f,  0.5f,  0.5f,   0.5f,  0.5f,  0.5f,   0.5f,  0.5f, -0.5f,  -0.5f,  0.5f, -0.5f
        };
        float[] uvs = {
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1
        };
        int[] indices = {
                 0,  1,  2,   0,  2,  3,   // передняя
                 4,  5,  6,   4,  6,  7,   // задняя
                 8,  9, 10,   8, 10, 11,   // левая
                12, 13, 14,  12, 14, 15,   // правая
                16, 17, 18,  16, 18, 19,   // нижняя
                20, 21, 22,  20, 22, 23    // верхняя
        };
        return new MeshData(positions, uvs, indices);
    }

    // Процедурная шахматная текстура 128x128 — для проверки пути загрузки текстур.
    private static Texture checkerTexture() {
        int cells = 8;
        int cellSize = 16;
        int size = cells * cellSize;
        byte[] pixels = new byte[size * size * 4];

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean bright = ((x / cellSize) + (y / cellSize)) % 2 == 0;
                byte value = (byte) (bright ? 235 : 45);
                int index = (y * size + x) * 4;
                pixels[index] = value;
                pixels[index + 1] = value;
                pixels[index + 2] = value;
                pixels[index + 3] = (byte) 255;
            }
        }
        return Texture.fromRgba(size, size, pixels);
    }

    // Модель с именем файла — для раскладки в сцене.
    private record LoadedModel(String name, Model model) {}
}
