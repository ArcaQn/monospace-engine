package monospace.world;

import monospace.app.BlockInteraction;
import monospace.app.PlayerController;
import monospace.camera.Camera;
import monospace.camera.PlayerPose;
import monospace.config.EngineConfig;
import monospace.scene.Scene;
import monospace.world.block.BlockType;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки каталога миров и связей порталов. OpenGL здесь не нужен:
 * мир создаётся, но сцена не загружается.
 */
class WorldSystemTest {

    @Test
    void catalogContainsFiveWorldsAndValidPortals() {
        EngineConfig config = EngineConfig.load();
        WorldCatalog catalog = WorldCatalog.load(config);

        assertEquals(5, catalog.worlds().size());
        assertTrue(catalog.worlds().containsKey("lucid_meadow"));
        assertTrue(catalog.worlds().containsKey("pale_dream"));
        assertTrue(catalog.worlds().containsKey("endless_halls"));
        assertTrue(catalog.worlds().containsKey("void_garden"));
        assertTrue(catalog.worlds().containsKey("still_fields"));

        for (WorldConfig world : catalog.worlds().values()) {
            assertFalse(world.portals().isEmpty(), "world has no portals: " + world.id());
            for (PortalSpec portal : world.portals()) {
                WorldConfig target = catalog.config(portal.targetWorld());
                assertNotNull(target, "missing target world: " + portal.targetWorld());
                assertTrue(target.portals().stream()
                                .anyMatch(candidate -> candidate.id().equals(portal.targetPortal())),
                        "missing target portal: " + portal.targetPortal());
            }
        }
    }

    @Test
    void editsSurviveWorldChunkUnload() {
        EngineConfig config = EngineConfig.load();
        WorldCatalog catalog = WorldCatalog.load(config);
        WorldConfig worldConfig = catalog.config("lucid_meadow");
        World world = new World(worldConfig, new WorldState(worldConfig.id()),
                config, Map.of(), new PlayerController(null));

        WorldPortal portal = world.portal("to_pale_dream");
        assertNotNull(portal);
        int x = portal.block().x() + 2;
        int y = portal.block().y() + 1;
        int z = portal.block().z();

        world.chunks().update(portal.block().x(), portal.block().y(), portal.block().z());
        assertTrue(world.chunks().setBlock(x, y, z, BlockType.STONE));
        world.chunks().clearLoaded();
        world.chunks().update(portal.block().x(), portal.block().y(), portal.block().z());

        assertEquals(BlockType.STONE, world.chunks().blockAt(x, y, z));
    }

    @Test
    void rightClickOnPortalQueuesTransition() {
        EngineConfig config = EngineConfig.load();
        WorldCatalog catalog = WorldCatalog.load(config);
        WorldConfig worldConfig = catalog.config("lucid_meadow");
        World world = new World(worldConfig, new WorldState(worldConfig.id()),
                config, Map.of(), new PlayerController(null));

        WorldPortal portal = world.portal("to_pale_dream");
        assertNotNull(portal);
        world.chunks().update(portal.block().x(), portal.block().y(), portal.block().z());

        BlockInteraction interaction = new BlockInteraction(world.chunks(), new Scene(),
                config, new PlayerController(world.chunks()), Map.of(), world.portals());
        Camera camera = new Camera(true, 60.0f);
        camera.setPose(new PlayerPose(portal.block().x() + 0.5f,
                portal.block().y() + 0.5f, portal.block().z() + 3.5f, 0.0f, 0.0f));

        interaction.update(camera, 1.0f / 60.0f, false, true);

        WorldPortal pending = interaction.takePendingPortal();
        assertNotNull(pending);
        assertEquals(portal.id(), pending.id());
    }

    @Test
    void portalBlockIsGeneratedInWorldChunks() {
        EngineConfig config = EngineConfig.load();
        WorldCatalog catalog = WorldCatalog.load(config);
        WorldConfig worldConfig = catalog.config("lucid_meadow");
        World world = new World(worldConfig, new WorldState(worldConfig.id()),
                config, Map.of(), new PlayerController(null));

        WorldPortal portal = world.portal("to_pale_dream");
        assertNotNull(portal);
        world.chunks().update(portal.block().x(), portal.block().y(), portal.block().z());
        assertEquals(BlockType.PORTAL,
                world.chunks().blockAt(portal.block().x(), portal.block().y(), portal.block().z()));
    }
}
