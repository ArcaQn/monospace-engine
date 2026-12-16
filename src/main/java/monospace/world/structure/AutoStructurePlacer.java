package monospace.world.structure;

import monospace.world.AutoStructureSpec;
import monospace.world.WorldConfig;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;

import java.util.ArrayList;
import java.util.List;

/**
 * Создаёт фичи автоматического размещения пользовательских структур.
 *
 * Каждая запись в массиве structures становится одной фичей, которая
 * разбрасывает копии шаблона по миру. Никаких отдельных экземпляров
 * структур в состоянии мира не хранится.
 */
public final class AutoStructurePlacer {

    private AutoStructurePlacer() {
    }

    public static List<WorldStructure> create(WorldConfig config,
                                               WorldGenerator generator,
                                               StructureCatalog catalog) {
        List<WorldStructure> result = new ArrayList<>();
        for (AutoStructureSpec spec : config.structures()) {
            StructureTemplate template = catalog.find(spec.template());
            if (template == null) {
                System.err.println("Auto structure template not found: " + spec.template());
                continue;
            }
            result.add(new ScatteredStructureFeature(template, spec.template(),
                    generator, config.seed(), spec.spacing(), spec.chance()));
            System.out.println("Auto structure: " + spec.template()
                    + " every " + spec.spacing()
                    + " blocks, chance " + spec.chance());
        }
        return result;
    }
}
