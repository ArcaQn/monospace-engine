package monospace.world;

/**
 * Тип блока мира.
 *
 * Номер типа (id) хранится в массиве блоков чанка, поэтому менять порядок
 * констант нельзя: id попадает в сохранённые данные. Новые типы (вода, песок,
 * разные породы) добавляются только в конец списка.
 *
 * Цвет хранится рядом с типом: при сборке геометрии на каждый тип создаётся
 * отдельный материал.
 */
public enum BlockType {
    AIR(0, 0.0f, 0.0f, 0.0f),
    STONE(1, 0.52f, 0.52f, 0.56f),
    DIRT(2, 0.44f, 0.32f, 0.22f),
    GRASS(3, 0.32f, 0.64f, 0.27f);

    private static final BlockType[] BY_ID = new BlockType[values().length];

    static {
        for (BlockType type : values()) {
            BY_ID[type.id] = type;
        }
    }

    private final int id;
    private final float red;
    private final float green;
    private final float blue;

    BlockType(int id, float red, float green, float blue) {
        this.id = id;
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    public int id() {
        return id;
    }

    // Обратное преобразование номера в тип: используется при чтении массива блоков.
    public static BlockType byId(int id) {
        if (id < 0 || id >= BY_ID.length) {
            return AIR;
        }
        return BY_ID[id];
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
