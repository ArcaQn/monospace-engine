package monospace.world.generation;

/**
 * Необязательная возможность генератора: уметь назвать биом в точке.
 * Фичи (деревья, кустарники) используют это, но не требуют от всех миров.
 */
public interface BiomeProvider {

    Biome biomeAt(int x, int z);
}
