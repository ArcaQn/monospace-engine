package monospace.app;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import monospace.camera.Camera;
import monospace.camera.PlayerPose;
import monospace.world.block.BlockAccess;
import monospace.world.block.BlockType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверяет полный путь выделения: F7-режим, два клика по разным блокам
 * и автоматическое сохранение JSON в подменённый каталог.
 */
class StructureSelectionToolTest {

    private static final BlockAccess WORLD = (x, y, z) -> {
        if (y == 0 && z == 0 && (x == 0 || x == 1)) {
            return BlockType.STONE;
        }
        return BlockType.AIR;
    };

    @Test
    void rightClickKeepsCornerCoordinateButExcludesBlock(@TempDir Path tempDir) throws IOException {
        StructureSelectionTool tool = new StructureSelectionTool(true, tempDir);
        tool.toggle();

        Camera camera = new Camera(true, 60.0f);
        camera.setPose(new PlayerPose(0.5f, 0.5f, 3.5f, 0.0f, 0.0f));
        assertTrue(tool.onClick(camera, WORLD, 8.0f, false));

        camera.setPose(new PlayerPose(1.5f, 0.5f, 3.5f, 0.0f, 0.0f));
        assertTrue(tool.onClick(camera, WORLD, 8.0f, true));

        Path file = Files.list(tempDir).findFirst().orElseThrow();
        JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        // Первый угол (0,0,0) входит, второй (1,0,0) задан ПКМ и не записывается.
        assertEquals(2, json.getAsJsonArray("size").get(0).getAsInt());
        assertEquals(1, json.getAsJsonArray("size").get(1).getAsInt());
        assertEquals(1, json.getAsJsonArray("size").get(2).getAsInt());
        assertEquals(1, json.getAsJsonArray("blocks").size());
    }

    @Test
    void twoClicksCreateJsonRelativeToFirstCorner(@TempDir Path tempDir) throws IOException {
        StructureSelectionTool tool = new StructureSelectionTool(true, tempDir);
        tool.toggle();

        Camera camera = new Camera(true, 60.0f);
        camera.setPose(new PlayerPose(0.5f, 0.5f, 3.5f, 0.0f, 0.0f));
        assertTrue(tool.onClick(camera, WORLD, 8.0f, false));

        camera.setPose(new PlayerPose(1.5f, 0.5f, 3.5f, 0.0f, 0.0f));
        assertTrue(tool.onClick(camera, WORLD, 8.0f, false));

        List<Path> files;
        try (var stream = Files.list(tempDir)) {
            files = stream.toList();
        }
        assertEquals(1, files.size());

        JsonObject json = JsonParser.parseString(Files.readString(files.get(0))).getAsJsonObject();
        assertEquals(2, json.getAsJsonArray("size").get(0).getAsInt());
        assertEquals(1, json.getAsJsonArray("size").get(1).getAsInt());
        assertEquals(1, json.getAsJsonArray("size").get(2).getAsInt());
        assertEquals(2, json.getAsJsonArray("blocks").size());
        assertNotNull(json.get("palette"));
    }
}
