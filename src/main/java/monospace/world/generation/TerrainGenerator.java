package monospace.world.generation;

import monospace.world.chunk.Chunk;
import monospace.world.block.BlockType;

/**
 * Природный генератор: холмы, горы, пустыни, леса и равнины.
 *
 * Высота строится из двух полей шума: обычного рельефа и «горного» множителя.
 * Биом выбирается по температуре и влажности — тоже полям шума. Генерация
 * остаётся чистой функцией координат и seed, поэтому соседние чанки стыкуются,
 * а выгруженный мир можно сгенерировать заново без искажений.
 */
public final class TerrainGenerator implements WorldGenerator, BiomeProvider {

    private final PerlinNoise heightNoise;
    private final PerlinNoise mountainNoise;
    private final PerlinNoise temperatureNoise;
    private final PerlinNoise humidityNoise;

    private final float amplitude;
    private final float frequency;
    private final float surfaceOffsetY;
    private final float mountainAmplitude;
    private final float mountainThreshold;

    public TerrainGenerator(long seed, float amplitude, float frequency, float surfaceOffsetY) {
        this(seed, amplitude, frequency, surfaceOffsetY, 18.0f, 0.25f);
    }

    public TerrainGenerator(long seed, float amplitude, float frequency, float surfaceOffsetY,
                            float mountainAmplitude, float mountainThreshold) {
        this.heightNoise = new PerlinNoise(seed);
        // Разные смещения seed дают независимые поля, но мир остаётся воспроизводимым.
        this.mountainNoise = new PerlinNoise(seed + 7919L);
        this.temperatureNoise = new PerlinNoise(seed + 104729L);
        this.humidityNoise = new PerlinNoise(seed + 1299709L);
        this.amplitude = amplitude;
        this.frequency = frequency;
        this.surfaceOffsetY = surfaceOffsetY;
        this.mountainAmplitude = Math.max(0.0f, mountainAmplitude);
        this.mountainThreshold = Math.max(0.0f, Math.min(0.95f, mountainThreshold));
    }

    // Мировая высота верхнего блока поверхности в точке (x, z).
    @Override
    public int surfaceHeight(int x, int z) {
        float base = fractialNoise(heightNoise, x * frequency, z * frequency);
        float mountain = mountainFactor(x, z);
        return Math.round(surfaceOffsetY + base * amplitude
                + mountain * mountain * mountainAmplitude);
    }

    // Биом выбирается независимо от высоты: горы важнее климата,
    // иначе на вершине мог бы оказаться «лес».
    @Override
    public Biome biomeAt(int x, int z) {
        if (mountainNoise.noise(x * frequency * 0.45f, z * frequency * 0.45f) > 0.55f) {
            return Biome.MOUNTAINS;
        }

        float temperature = temperatureNoise.noise(x * 0.004f, z * 0.004f);
        float humidity = humidityNoise.noise(x * 0.004f, z * 0.004f);
        if (temperature > 0.25f && humidity < -0.15f) {
            return Biome.DESERT;
        }
        if (humidity > 0.15f) {
            return Biome.FOREST;
        }
        return Biome.PLAINS;
    }

    @Override
    public void generate(Chunk chunk) {
        int sizeXZ = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = chunk.worldMinY() + chunk.sizeY() - 1;

        for (int localX = 0; localX < sizeXZ; localX++) {
            for (int localZ = 0; localZ < sizeXZ; localZ++) {
                int worldX = chunk.worldMinX() + localX;
                int worldZ = chunk.worldMinZ() + localZ;
                int surface = surfaceHeight(worldX, worldZ);
                Biome biome = biomeAt(worldX, worldZ);

                int to = Math.min(surface, maxY);
                for (int worldY = minY; worldY <= to; worldY++) {
                    int localY = worldY - minY;
                    chunk.set(localX, localY, localZ,
                            blockAtColumn(worldX, worldY, worldZ, surface, biome));
                }
            }
        }
    }

    @Override
    public BlockType blockAt(int worldX, int worldY, int worldZ) {
        int surface = surfaceHeight(worldX, worldZ);
        if (worldY > surface) {
            return BlockType.AIR;
        }
        return blockAtColumn(worldX, worldY, worldZ, surface, biomeAt(worldX, worldZ));
    }

    private BlockType blockAtColumn(int x, int y, int z, int surface, Biome biome) {
        int depth = surface - y;
        if (depth == 0) {
            return switch (biome) {
                case MOUNTAINS -> BlockType.STONE;
                case DESERT -> BlockType.SAND;
                default -> BlockType.GRASS;
            };
        }
        if (depth <= 2) {
            return biome == Biome.DESERT ? BlockType.SAND : BlockType.DIRT;
        }

        int hash = coordinateHash(x, y, z);
        if (depth > 10 && hash % 211 == 0) {
            return BlockType.CRYSTAL;
        }
        if (depth > 5 && hash % 53 == 0) {
            return BlockType.METAL;
        }
        return BlockType.STONE;
    }

    private static int coordinateHash(int x, int y, int z) {
        int hash = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        return hash & 0x7fffffff;
    }

    // Горный множитель 0..1: ниже порога — обычный рельеф, выше — горы.
    private float mountainFactor(int x, int z) {
        float value = mountainNoise.noise(x * frequency * 0.45f, z * frequency * 0.45f);
        if (value <= mountainThreshold) {
            return 0.0f;
        }
        return (value - mountainThreshold) / (1.0f - mountainThreshold);
    }

    private static float fractialNoise(PerlinNoise noise, float x, float z) {
        float sum = noise.noise(x, z);
        sum += 0.5f * noise.noise(x * 2.0f, z * 2.0f);
        return sum / 1.5f;
    }
}
