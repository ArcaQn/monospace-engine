package monospace.app;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import monospace.camera.Camera;
import monospace.world.SelectionBox;
import monospace.world.StructureJson;
import monospace.world.block.BlockAccess;
import monospace.world.block.BlockHit;
import monospace.world.block.BlockPos;
import monospace.world.block.BlockRaycaster;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Инструмент выделения структуры двумя кликами ЛКМ.
 *
 * F7 включает и выключает режим. Первый клик задаёт первый угол, второй —
 * противоположный; после второго выделение сохраняется в structures/*.json.
 * ЛКМ включает кликнутый блок в структуру, ПКМ оставляет его координату
 * границей, но не записывает сам блок — в структуре он считается воздухом.
 * Пока инструмент активен, обычное разрушение и установка блоков отключены.
 */
public final class StructureSelectionTool {

    private final boolean enabled;
    private final Path outputDirectory;
    private boolean active;
    private BlockPos first;
    private BlockPos second;
    private boolean firstAir;
    private boolean secondAir;

    public StructureSelectionTool(boolean enabled) {
        this(enabled, Path.of("structures"));
    }

    // Каталог можно подменить в тестах, чтобы не писать в рабочий каталог проекта.
    StructureSelectionTool(boolean enabled, Path outputDirectory) {
        this.enabled = enabled;
        this.outputDirectory = outputDirectory;
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean active() {
        return active;
    }

    public BlockPos first() {
        return first;
    }

    public BlockPos second() {
        return second;
    }

    public void toggle() {
        if (!enabled) {
            return;
        }
        active = !active;
        clear();
        System.out.println(active ? "Structure selection: ON" : "Structure selection: OFF");
    }

    public void clear() {
        first = null;
        second = null;
        firstAir = false;
        secondAir = false;
    }

    // Область для контура. После первого клика показываем один блок,
    // после второго — весь параллелепипед.
    public SelectionBox box() {
        if (!active || first == null) {
            return null;
        }
        return SelectionBox.of(first, second != null ? second : first);
    }

    /**
     * Обрабатывает клик ЛКМ по блоку. Возвращает true, если клик был использован
     * инструментом и не должен передаваться в BlockInteraction.
     */
    public boolean onClick(Camera camera, BlockAccess access, float reach,
                           boolean cornerAir) {
        if (!active) {
            return false;
        }
        BlockHit hit = BlockRaycaster.cast(
                camera.position().x, camera.position().y, camera.position().z,
                camera.lookDirection().x, camera.lookDirection().y, camera.lookDirection().z,
                reach, access);
        if (hit == null) {
            return true;
        }

        BlockPos pos = new BlockPos(hit.x(), hit.y(), hit.z());
        if (first == null || second != null) {
            // Новое выделение.
            first = pos;
            second = null;
            firstAir = cornerAir;
            secondAir = false;
            System.out.println("Structure selection: first corner "
                    + pos.x() + " " + pos.y() + " " + pos.z()
                    + (cornerAir ? " (air)" : ""));
        } else {
            second = pos;
            secondAir = cornerAir;
            System.out.println("Structure selection: second corner "
                    + pos.x() + " " + pos.y() + " " + pos.z()
                    + (cornerAir ? " (air)" : ""));
            save(access);
        }
        return true;
    }

    private void save(BlockAccess access) {
        if (first == null || second == null) {
            return;
        }

        SelectionBox box = SelectionBox.of(first, second);
        String baseName = "selection_" + first.x() + "_" + first.y() + "_" + first.z();
        JsonObject json = StructureJson.toJson(access, first, second, baseName,
                firstAir, secondAir);

        try {
            Files.createDirectories(outputDirectory);
            Path file = uniquePath(outputDirectory, baseName);
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(file, gson.toJson(json) + System.lineSeparator(),
                    StandardCharsets.UTF_8);
            int savedBlocks = json.getAsJsonArray("blocks").size();
            System.out.println("Structure saved: " + file
                    + " (" + box.sizeX() + "x" + box.sizeY() + "x" + box.sizeZ()
                    + ", " + savedBlocks + " non-air blocks)");
        } catch (IOException e) {
            System.err.println("Failed to save structure: " + e.getMessage());
        }
    }

    private static Path uniquePath(Path directory, String baseName) {
        Path path = directory.resolve(baseName + ".json");
        int suffix = 2;
        while (Files.exists(path)) {
            path = directory.resolve(baseName + "_" + suffix + ".json");
            suffix++;
        }
        return path;
    }
}
