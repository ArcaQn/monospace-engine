package monospace.world;

/**
 * Тип блока мира.
 *
 * Цвет хранится рядом с типом, потому что при сборке сетки на каждый тип
 * создаётся отдельный материал. Новые типы (вода, песок, камень разных пород)
 * добавляются здесь же — остальной код перечислять их не должен.
 */
public enum BlockType {
    AIR(0.0f, 0.0f, 0.0f),
    STONE(0.52f, 0.52f, 0.56f),
    DIRT(0.44f, 0.32f, 0.22f),
    GRASS(0.32f, 0.64f, 0.27f);

    private final float red;
    private final float green;
    private final float blue;

    BlockType(float red, float green, float blue) {
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    public float red() {
        return red;
    }

    public float green() {
        return green;
    }

    public float blue() {
        return blue;
    }

    // Воздух — это отсутствие блока: он не рисуется и не перекрывает соседей.
    public boolean solid() {
        return this != AIR;
    }
}
