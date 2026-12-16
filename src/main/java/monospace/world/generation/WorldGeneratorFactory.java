package monospace.world.generation;

import monospace.world.WorldConfig;

/**
 * Создаёт генератор по типу, указанному в конфигурации мира.
 * Новая фабрика регистрируется один раз и не требует правок WorldManager.
 */
public interface WorldGeneratorFactory {

    String type();

    WorldGenerator create(WorldConfig config);
}
