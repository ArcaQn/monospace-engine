package monospace.world.generation.feature;

import com.google.gson.JsonObject;
import monospace.world.FeatureSpec;
import monospace.world.block.BlockPos;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;
import monospace.world.structure.StructureCatalog;
import monospace.world.structure.StructureTemplate;

/**
 * Фича "structure": берёт сохранённый JSON-шаблон и ставит его в указанную
 * точку мира. По умолчанию ни один мир не содержит таких фич — структуры
 * подключаются только явно через конфигурацию мира.
 */
final class StructureFeatureFactory implements WorldFeatureFactory {

    @Override
    public String type() {
        return "structure";
    }

    @Override
    public WorldStructure create(FeatureSpec spec, WorldGenerator generator,
                                 StructureCatalog structures) {
        JsonObject params = spec.params();
        String templateId = params.has("template") ? params.get("template").getAsString() : "";
        StructureTemplate template = structures.find(templateId);
        if (template == null) {
            System.err.println("Structure template not found: " + templateId);
            return null;
        }

        int x = params.has("x") ? params.get("x").getAsInt() : 0;
        int y = params.has("y") ? params.get("y").getAsInt() : 0;
        int z = params.has("z") ? params.get("z").getAsInt() : 0;
        System.out.println("Structure feature: " + templateId
                + " at " + x + " " + y + " " + z);
        return new StructureFeature(template, new BlockPos(x, y, z));
    }
}
