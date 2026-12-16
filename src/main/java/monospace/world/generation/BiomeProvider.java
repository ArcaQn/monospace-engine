package monospace.world.generation;

/**
 * Необязательная возможность генератора: уметь назвать биом в точке.
 * Фичи (деревья, кустарники) используют это, но не требуют от всех миров.
 */
public interface BiomeProvider {

    Biome biomeAt(int x, int z);

    // Перегрузка для случаев, когда высота поверхности уже известна:
    // позволяет не пересчитывать шум повторно.
    default Biome biomeAt(int x, int z, int ground) {
        return biomeAt(x, z);
    }
}
