package monospace.world.structure;

import monospace.world.AutoStructureSpec;
import monospace.world.SpawnSpec;
import monospace.world.WorldConfig;
import monospace.world.block.BlockPos;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;
import monospace.world.generation.feature.StructureFeature;
import monospace.world.structure.StructureCatalog;
import monospace.world.structure.StructureTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Автоматически размещает сохранённые структуры возле точки появления.
 *
 * Достаточно указать template в массиве structures. Первая структура ставится
 * перед игроком, остальные — сеткой с шагом spacing. Высота подбирается так,
 * чтобы самый нижний блок шаблона оказался на поверхности.
 */
public final class AutoStructurePlacer {

    private AutoStructurePlacer() {
    }

    public static List<WorldStructure> create(WorldConfig config,
                                               WorldGenerator generator,
                                               StructureCatalog catalog) {
        List<WorldStructure> result = new ArrayList<>();
        SpawnSpec spawn = config.spawn();
        for (AutoStructureSpec spec : config.structures()) {
            StructureTemplate template = catalog.find(spec.template());
            if (template == null) {
                System.err.println("Auto structure template not found: " + spec.template());
                continue;
            }
            result.addAll(place(template, spec.template(), spawn.x(), spawn.z(),
                    spawn.y(), spec.count(), spec.spacing(), generator));
        }
        return result;
    }

    public static List<WorldStructure> place(StructureTemplate template, String name,
                                              int spawnX, int spawnZ, Integer spawnY,
                                              int count, int spacing,
                                              WorldGenerator generator) {
        List<WorldStructure> result = new ArrayList<>();
        int safeCount = Math.max(1, count);
        int safeSpacing = Math.max(8, spacing);
        int columns = (int) Math.ceil(Math.sqrt(safeCount));

        for (int index = 0; index < safeCount; index++) {
            int x = spawnX + (index % columns) * safeSpacing;
            int z = spawnZ - 16 - (index / columns) * safeSpacing;
            int surface = maxSurface(template, generator, x, z);
            if (surface < 0) {
                surface = spawnY != null ? spawnY : 0;
            }
            int originY = surface + 1 - template.minY();
            result.add(new StructureFeature(template, new BlockPos(x, originY, z)));
            System.out.println("Auto structure: " + name
                    + " at " + x + " " + originY + " " + z);
        }
        return result;
    }

    // Берём самую высокую поверхность под всеми блоками шаблона, чтобы
    // структура не ушла в склон.
    private static int maxSurface(StructureTemplate template, WorldGenerator generator,
                                  int originX, int originZ) {
        int max = -1;
        for (BlockPos local : template.blocks().keySet()) {
            max = Math.max(max, generator.surfaceHeight(originX + local.x(),
                    originZ + local.z()));
        }
        if (max < 0) {
            max = generator.surfaceHeight(originX, originZ);
        }
        return max;
    }
}
