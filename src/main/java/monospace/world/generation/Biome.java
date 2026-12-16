package monospace.world.generation;

/**
 * Биом природного мира. Множители задают, насколько густо в нём растут
 * деревья и кустарники. Конкретные блоки поверхности выбирает генератор.
 */
public enum Biome {
    OCEAN(0.0f, 0.0f),
    BEACH(0.0f, 0.0f),
    PLAINS(0.5f, 0.8f),
    FOREST(3.0f, 0.4f),
    DESERT(0.0f, 0.0f),
    TAIGA(1.5f, 0.2f),
    SNOWY(0.5f, 0.05f),
    MOUNTAINS(0.15f, 0.05f);

    private final float treeDensityMultiplier;
    private final float shrubDensityMultiplier;

    Biome(float treeDensityMultiplier, float shrubDensityMultiplier) {
        this.treeDensityMultiplier = treeDensityMultiplier;
        this.shrubDensityMultiplier = shrubDensityMultiplier;
    }

    public float treeDensityMultiplier() {
        return treeDensityMultiplier;
    }

    public float shrubDensityMultiplier() {
        return shrubDensityMultiplier;
    }
}
