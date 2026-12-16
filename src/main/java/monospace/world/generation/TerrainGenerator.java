package monospace.world.generation;

import monospace.world.chunk.Chunk;
import monospace.world.block.BlockType;

/**
 * Природный генератор в духе Minecraft Beta 1.7.3.
 *
 * Рельеф строится из нескольких независимых полей шума:
 * - континентальность решает, где океан и где суша;
 * - крупные холмы задают основную форму;
 * - горный шум добавляет редкие высокие хребты;
 * - мелкий шум добавляет неровности, но не превращает мир в «стиральную доску».
 *
 * Климат (температура и влажность) задаёт биом, а высота, биом и крутизна —
 * материалы поверхности. Вода заполняет всё ниже уровня моря, поэтому озёра,
 * реки и океан получают один согласованный уровень.
 *
 * Генерация — чистая функция координат и seed: границы чанков совпадают,
 * а один и тот же seed всегда даёт один и тот же мир.
 */
public final class TerrainGenerator implements WorldGenerator, BiomeProvider {

    private static final float CONTINENT_FREQUENCY = 0.0016f;
    private static final float HILL_FREQUENCY = 0.007f;
    private static final float MOUNTAIN_FREQUENCY = 0.0032f;
    private static final float DETAIL_FREQUENCY = 0.035f;
    private static final float CLIMATE_FREQUENCY = 0.006f;
    private static final float RIVER_FREQUENCY = 0.0035f;

    private final PerlinNoise continents;
    private final PerlinNoise hills;
    private final PerlinNoise mountains;
    private final PerlinNoise detail;
    private final PerlinNoise temperature;
    private final PerlinNoise humidity;
    private final PerlinNoise rivers;

    private final int seaLevel;
    private final float terrainScale;
    private final float mountainScale;
    private final float detailScale;

    public TerrainGenerator(long seed) {
        this(seed, 64, 1.0f, 1.0f, 1.0f);
    }

    public TerrainGenerator(long seed, int seaLevel,
                            float terrainScale, float mountainScale, float detailScale) {
        this.continents = new PerlinNoise(seed);
        this.hills = new PerlinNoise(seed + 341873128712L);
        this.mountains = new PerlinNoise(seed + 132897987541L);
        this.detail = new PerlinNoise(seed + 42317861L);
        this.temperature = new PerlinNoise(seed + 104729L);
        this.humidity = new PerlinNoise(seed + 1299709L);
        this.rivers = new PerlinNoise(seed + 7919L);
        this.seaLevel = seaLevel;
        this.terrainScale = Math.max(0.1f, terrainScale);
        this.mountainScale = Math.max(0.0f, mountainScale);
        this.detailScale = Math.max(0.0f, detailScale);
    }

    public int seaLevel() {
        return seaLevel;
    }

    @Override
    public int surfaceHeight(int x, int z) {
        float continent = fbm(continents, x * CONTINENT_FREQUENCY, z * CONTINENT_FREQUENCY,
                4, 2.0f, 0.5f);
        float hillValue = fbm(hills, x * HILL_FREQUENCY, z * HILL_FREQUENCY, 4, 2.0f, 0.5f);
        float details = fbm(detail, x * DETAIL_FREQUENCY, z * DETAIL_FREQUENCY, 3, 2.0f, 0.5f);
        float mountainNoise = fbm(mountains, x * MOUNTAIN_FREQUENCY, z * MOUNTAIN_FREQUENCY,
                3, 2.0f, 0.5f);

        // Плавный переход от океана к суше: 0 — глубоко, 1 — суша.
        float land = smoothstep(-0.50f, 0.00f, continent + 0.05f);

        // Горы появляются только на суше и только там, где горный шум высок.
        float mountainMask = smoothstep(0.10f, 0.50f, mountainNoise) * land;
        float mountainHeight = mountainMask * mountainMask * 38.0f * mountainScale;

        // Климат слегка меняет высоту: влажные и холодные области выше,
        // жаркие пустынные — ниже.
        float temp = fbm(temperature, x * CLIMATE_FREQUENCY, z * CLIMATE_FREQUENCY,
                3, 2.0f, 0.5f);
        float humidityValue = fbm(humidity, x * CLIMATE_FREQUENCY, z * CLIMATE_FREQUENCY,
                3, 2.0f, 0.5f);
        float climateBias = humidityValue * 2.2f
                - Math.max(0.0f, temp - 0.18f) * 2.0f
                + Math.max(0.0f, -temp) * 1.2f;

        float oceanHeight = seaLevel - 12.0f - (1.0f - land) * 22.0f
                + hillValue * 2.0f * terrainScale;
        float landHeight = seaLevel + 12.0f
                + continent * 9.0f * terrainScale
                + hillValue * (3.0f + 5.0f * land) * terrainScale
                + details * 1.8f * detailScale
                + mountainHeight
                + climateBias * land;

        float height = oceanHeight + (landHeight - oceanHeight) * land;

        // Реки: узкая линия около нуля шума вырезает долину до уровня моря.
        // Работаем только на суше, чтобы не рисовать «каналы» на дне океана.
        if (land > 0.55f && height > seaLevel - 1.0f) {
            float riverNoise = Math.abs(fbm(rivers, x * RIVER_FREQUENCY, z * RIVER_FREQUENCY,
                    3, 2.0f, 0.5f));
            float river = 1.0f - smoothstep(0.018f, 0.085f, riverNoise);
            height += (seaLevel - 2.0f - height) * river * 0.75f;
        }

        return Math.round(height);
    }

    @Override
    public Biome biomeAt(int x, int z) {
        return biomeAt(x, z, surfaceHeight(x, z));
    }

    @Override
    public Biome biomeAt(int x, int z, int ground) {
        float mountain = fbm(mountains, x * MOUNTAIN_FREQUENCY, z * MOUNTAIN_FREQUENCY,
                3, 2.0f, 0.5f);
        float temp = fbm(temperature, x * CLIMATE_FREQUENCY, z * CLIMATE_FREQUENCY,
                3, 2.0f, 0.5f);
        float humidityValue = fbm(humidity, x * CLIMATE_FREQUENCY, z * CLIMATE_FREQUENCY,
                3, 2.0f, 0.5f);

        if (ground <= seaLevel - 1) {
            return Biome.OCEAN;
        }
        if (ground <= seaLevel + 1 && mountain < 0.3f) {
            return Biome.BEACH;
        }
        if (mountain > 0.35f || ground > seaLevel + 33) {
            return Biome.MOUNTAINS;
        }
        if (temp < -0.2f) {
            return Biome.SNOWY;
        }
        if (temp < -0.04f || ground > seaLevel + 25) {
            return Biome.TAIGA;
        }
        if (temp > 0.12f && humidityValue < -0.03f) {
            return Biome.DESERT;
        }
        if (humidityValue > 0.08f) {
            return Biome.FOREST;
        }
        return Biome.PLAINS;
    }

    @Override
    public void generate(Chunk chunk) {
        int sizeXZ = chunk.sizeXZ();
        int minY = chunk.worldMinY();
        int maxY = chunk.worldMinY() + chunk.sizeY() - 1;

        // Считаем высоты один раз на чанк вместе с каймой: так slope не
        // вызывает surfaceHeight ещё два раза для каждой колонки.
        int side = sizeXZ + 2;
        int[] heights = new int[side * side];
        for (int localX = -1; localX <= sizeXZ; localX++) {
            for (int localZ = -1; localZ <= sizeXZ; localZ++) {
                heights[(localX + 1) * side + (localZ + 1)] = surfaceHeight(
                        chunk.worldMinX() + localX, chunk.worldMinZ() + localZ);
            }
        }

        for (int localX = 0; localX < sizeXZ; localX++) {
            for (int localZ = 0; localZ < sizeXZ; localZ++) {
                int worldX = chunk.worldMinX() + localX;
                int worldZ = chunk.worldMinZ() + localZ;
                int surface = heights[(localX + 1) * side + (localZ + 1)];
                int slope = Math.max(
                        Math.abs(heights[(localX + 2) * side + (localZ + 1)] - surface),
                        Math.abs(heights[(localX + 1) * side + (localZ + 2)] - surface));
                Biome biome = biomeAt(worldX, worldZ, surface);

                // Воду заполняем до уровня моря, даже если поверхность ниже.
                int columnTop = Math.max(surface, seaLevel);
                int to = Math.min(columnTop, maxY);
                for (int worldY = minY; worldY <= to; worldY++) {
                    BlockType type;
                    if (worldY > surface) {
                        type = worldY <= seaLevel ? BlockType.WATER : BlockType.AIR;
                    } else {
                        type = blockAtColumn(worldX, worldY, worldZ, surface, biome, slope);
                    }
                    chunk.set(localX, worldY - minY, localZ, type);
                }
            }
        }
    }

    @Override
    public BlockType blockAt(int worldX, int worldY, int worldZ) {
        int surface = surfaceHeight(worldX, worldZ);
        if (worldY > surface) {
            return worldY <= seaLevel ? BlockType.WATER : BlockType.AIR;
        }
        Biome biome = biomeAt(worldX, worldZ, surface);
        int slope = slopeAt(worldX, worldZ, surface);
        return blockAtColumn(worldX, worldY, worldZ, surface, biome, slope);
    }

    private BlockType blockAtColumn(int x, int y, int z, int surface, Biome biome, int slope) {
        int depth = surface - y;
        boolean underwater = surface < seaLevel;

        if (depth == 0) {
            if (underwater) {
                return surface >= seaLevel - 3 ? BlockType.SAND : BlockType.DIRT;
            }
            if (biome == Biome.OCEAN || biome == Biome.BEACH || biome == Biome.DESERT) {
                return BlockType.SAND;
            }
            if (biome == Biome.SNOWY || biome == Biome.TAIGA) {
                return BlockType.SNOW;
            }
            if (biome == Biome.MOUNTAINS) {
                if (surface > seaLevel + 45) {
                    return BlockType.SNOW;
                }
                return slope >= 2 ? BlockType.STONE : BlockType.GRASS;
            }
            if (surface > seaLevel + 55) {
                return BlockType.SNOW;
            }
            if (slope >= 3) {
                return BlockType.STONE;
            }
            return BlockType.GRASS;
        }

        if (depth <= 3) {
            if (biome == Biome.DESERT || biome == Biome.BEACH) {
                return BlockType.SAND;
            }
            return underwater && surface < seaLevel - 5 ? BlockType.SAND : BlockType.DIRT;
        }

        int hash = coordinateHash(x, y, z);
        if (depth > 12 && hash % 211 == 0) {
            return BlockType.CRYSTAL;
        }
        if (depth > 6 && hash % 53 == 0) {
            return BlockType.METAL;
        }
        return BlockType.STONE;
    }

    private int slopeAt(int x, int z, int surface) {
        int east = surfaceHeight(x + 1, z);
        int south = surfaceHeight(x, z + 1);
        return Math.max(Math.abs(east - surface), Math.abs(south - surface));
    }

    private static int coordinateHash(int x, int y, int z) {
        int hash = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        return hash & 0x7fffffff;
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = Math.max(0.0f, Math.min(1.0f, (value - edge0) / (edge1 - edge0)));
        return t * t * (3.0f - 2.0f * t);
    }

    private static float fbm(PerlinNoise noise, float x, float z,
                              int octaves, float lacunarity, float gain) {
        float sum = 0.0f;
        float amplitude = 1.0f;
        float frequency = 1.0f;
        float normalization = 0.0f;
        for (int i = 0; i < octaves; i++) {
            sum += noise.noise(x * frequency, z * frequency) * amplitude;
            normalization += amplitude;
            frequency *= lacunarity;
            amplitude *= gain;
        }
        return sum / normalization;
    }
}
