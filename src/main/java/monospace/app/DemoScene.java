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
import monospace.world.chunk.ChunkManager;
import monospace.world.generation.TerrainGenerator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Собирает демонстрационную сцену: чанки мира, модели из каталога и свет.
 * Отдельный класс, чтобы окно не знало, из чего состоит сцена.
 */
public final class DemoScene {

    // Зазор между моделями в ряду (в мировых единицах).
    private static final float MODEL_GAP = 2.0f;

    private DemoScene() {
    }

    /**
     * Строит сцену и возвращает управление чанками: их нужно обновлять каждый
     * кадр, поэтому окно хранит возвращённый объект.
     */
    public static WorldChunks build(Scene scene, EngineConfig config) {
        setUpLighting(scene, config);

        // Генератор рельефа — чистая функция от координат и seed.
        TerrainGenerator generator = new TerrainGenerator(
                config.worldSeed, config.worldAmplitude, config.worldFrequency,
                config.worldSurfaceOffsetY, List.of());
        ChunkManager manager = new ChunkManager(generator,
                config.chunkSizeXZ, config.chunkSectionHeight,
                config.chunkLoadRadiusXZ, config.chunkLoadRadiusY);

        System.out.println("World: seed=" + config.worldSeed
                + ", chunk=" + config.chunkSizeXZ + "x" + config.chunkSectionHeight
                + "x" + config.chunkSizeXZ
                + ", radius=" + config.chunkLoadRadiusXZ + "/" + config.chunkLoadRadiusY);

        WorldChunks worldChunks = new WorldChunks(manager, scene,
                config.chunkFadeIn, config.chunkFadeFrom);

        List<LoadedModel> models = loadAllModels(findModelFiles(config));
        if (!models.isEmpty()) {
            layoutModels(scene, models, generator);
        }

        return worldChunks;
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
    private static void layoutModels(Scene scene, List<LoadedModel> models, TerrainGenerator generator) {
        float totalWidth = 0f;
        for (LoadedModel m : models) {
            float[] bounds = boundsX(m.model());
            totalWidth += (bounds[1] - bounds[0]) + MODEL_GAP;
        }
        totalWidth -= MODEL_GAP;

        float cursor = -totalWidth / 2f;
        for (LoadedModel m : models) {
            float[] bounds = boundsX(m.model());
            addModelToScene(scene, m, cursor - bounds[0], generator);
            cursor += (bounds[1] - bounds[0]) + MODEL_GAP;
        }
    }

    // Создаёт объекты сцены для всех сеток одной модели и ставит их на рельеф.
    private static void addModelToScene(Scene scene, LoadedModel loaded, float xOffset,
                                        TerrainGenerator generator) {
        Model model = loaded.model();
        // Поверхность — верхняя грань верхнего блока колонки, поэтому +1.
        int surfaceY = generator.surfaceHeight((int) Math.floor(xOffset), 0) + 1;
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

    // Модель с именем файла — для раскладки в сцене.
    private record LoadedModel(String name, Model model) {}
}
