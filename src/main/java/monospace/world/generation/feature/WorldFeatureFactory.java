package monospace.world.generation.feature;

import monospace.world.FeatureSpec;
import monospace.world.generation.WorldGenerator;
import monospace.world.generation.WorldStructure;
import monospace.world.structure.StructureCatalog;

/**
 * Фабрика объектов/структур по типу из JSON. Как и генераторы, фичи
 * регистрируются в реестре, а не выбираются через switch в менеджере мира.
 */
public interface WorldFeatureFactory {

    String type();

    WorldStructure create(FeatureSpec spec, WorldGenerator generator,
                          StructureCatalog structures);
}
