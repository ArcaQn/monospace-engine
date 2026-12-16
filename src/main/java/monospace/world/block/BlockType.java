package monospace.world.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Описание типа блока: идентификатор, цвет, текстура и параметры освещения.
 *
 * Раньше это был enum с цветом. Теперь тип — объект, который создаётся через
 * builder и регистрируется в общем реестре: чтобы добавить блок, достаточно
 * одной строки в этом классе. Ни чанки, ни мешер, ни рендеринг менять не нужно —
 * они работают с реестром.
 *
 * Параметры освещения совпадают с тем, что уже умеет материал: цвет блика,
 * его резкость и излучение. Благодаря этому блок использует существующий
 * шейдер, а не отдельный путь рендеринга.
 */
public final class BlockType {

    private static final List<BlockType> REGISTRY = new ArrayList<>();
    private static final Map<Integer, BlockType> BY_ID = new HashMap<>();
    private static final Map<String, BlockType> BY_NAME = new HashMap<>();

    // --- Зарегистрированные типы ---

    public static final BlockType AIR = builder("air", 0)
            .notSolid()
            .color(0.0f, 0.0f, 0.0f)
            .build();

    public static final BlockType STONE = builder("stone", 1)
            .color(0.52f, 0.52f, 0.56f)
            .texture("textures/blocks/stone.png")
            .lighting(0.18f, 0.18f, 0.18f, 8.0f)
            .build();

    public static final BlockType DIRT = builder("dirt", 2)
            .color(0.44f, 0.32f, 0.22f)
            .texture("textures/blocks/dirt.png")
            .lighting(0.05f, 0.05f, 0.05f, 2.0f)
            .build();

    public static final BlockType GRASS = builder("grass", 3)
            .color(0.32f, 0.64f, 0.27f)
            .texture("textures/blocks/grass.png")
            .lighting(0.06f, 0.06f, 0.06f, 4.0f)
            .build();

    // Песок: светлее и матовый — почти без блика.
    public static final BlockType SAND = builder("sand", 4)
            .color(0.78f, 0.72f, 0.48f)
            .texture("textures/blocks/sand.png")
            .lighting(0.02f, 0.02f, 0.02f, 1.0f)
            .build();

    // Металл: сильный и резкий блик — проверка освещения.
    public static final BlockType METAL = builder("metal", 5)
            .color(0.55f, 0.58f, 0.66f)
            .texture("textures/blocks/metal.png")
            .lighting(0.85f, 0.85f, 0.9f, 96.0f)
            .build();

    // Кристалл: светится сам — проверка излучения.
    public static final BlockType CRYSTAL = builder("crystal", 6)
            .color(0.35f, 0.85f, 0.95f)
            .texture("textures/blocks/crystal.png")
            .lighting(0.6f, 0.6f, 0.7f, 64.0f)
            .emissive(0.25f, 0.8f, 0.95f, 0.8f)
            .build();

    public static final BlockType WOOD = builder("wood", 7)
            .color(0.42f, 0.27f, 0.13f)
            .texture("textures/blocks/wood.png")
            .lighting(0.03f, 0.03f, 0.03f, 4.0f)
            .build();

    public static final BlockType LEAVES = builder("leaves", 8)
            .color(0.20f, 0.55f, 0.22f)
            .texture("textures/blocks/leaves.png")
            .lighting(0.02f, 0.04f, 0.02f, 2.0f)
            .build();

    // Портал: сплошной блок, с которым игрок взаимодействует правой кнопкой.
    public static final BlockType PORTAL = builder("portal", 9)
            .color(0.45f, 0.25f, 0.95f)
            .texture("textures/blocks/portal.png")
            .lighting(0.8f, 0.5f, 1.0f, 64.0f)
            .emissive(0.55f, 0.25f, 1.0f, 1.2f)
            .build();

    // Материалы лиминального мира Dream.
    public static final BlockType DREAM_STONE = builder("dream_stone", 10)
            .color(0.25f, 0.22f, 0.34f)
            .texture("textures/blocks/dream_stone.png")
            .lighting(0.15f, 0.12f, 0.25f, 24.0f)
            .build();

    public static final BlockType DREAM_CRYSTAL = builder("dream_crystal", 11)
            .color(0.45f, 0.85f, 1.0f)
            .texture("textures/blocks/dream_crystal.png")
            .lighting(0.7f, 0.8f, 1.0f, 96.0f)
            .emissive(0.20f, 0.55f, 0.9f, 0.9f)
            .build();

    // Вода рисуется как обычный блок, но не мешает игроку: solid() нужен
    // мешеру для отсечения внутренних граней, blocking() — физике.
    public static final BlockType WATER = builder("water", 12)
            .color(0.18f, 0.34f, 0.72f)
            .texture("textures/blocks/water.png")
            .lighting(0.25f, 0.35f, 0.55f, 64.0f)
            .liquid()
            .build();

    public static final BlockType SNOW = builder("snow", 13)
            .color(0.88f, 0.91f, 0.96f)
            .texture("textures/blocks/snow.png")
            .lighting(0.04f, 0.04f, 0.05f, 2.0f)
            .build();

    private final int id;
    private final String name;
    private final boolean solid;
    private final boolean liquid;

    private final float red;
    private final float green;
    private final float blue;

    // Путь к файлу текстуры внутри resources; null — будет заглушка.
    private final String texturePath;

    private final float specularRed;
    private final float specularGreen;
    private final float specularBlue;
    private final float shininess;

    private final float emissiveRed;
    private final float emissiveGreen;
    private final float emissiveBlue;
    private final float emissiveIntensity;

    private BlockType(Builder builder) {
        this.id = builder.id;
        this.name = builder.name;
        this.solid = builder.solid;
        this.liquid = builder.liquid;
        this.red = builder.red;
        this.green = builder.green;
        this.blue = builder.blue;
        this.texturePath = builder.texturePath;

        this.specularRed = builder.specularRed;
        this.specularGreen = builder.specularGreen;
        this.specularBlue = builder.specularBlue;
        this.shininess = Math.max(1.0f, builder.shininess);
        this.emissiveRed = builder.emissiveRed;
        this.emissiveGreen = builder.emissiveGreen;
        this.emissiveBlue = builder.emissiveBlue;
        this.emissiveIntensity = builder.emissiveIntensity;
    }

    // --- Доступ к реестру ---

    public static List<BlockType> values() {
        return Collections.unmodifiableList(REGISTRY);
    }

    public static BlockType byId(int id) {
        BlockType type = BY_ID.get(id);
        return type != null ? type : AIR;
    }

    public static BlockType byName(String name) {
        BlockType type = BY_NAME.get(name);
        return type != null ? type : AIR;
    }

    // --- Свойства блока ---

    public int id() {
        return id;
    }

    public String name() {
        return name;
    }

    public boolean solid() {
        return solid;
    }

    public boolean liquid() {
        return liquid;
    }

    // Мешает ли блок движению. Вода не мешает, хотя и участвует в мешере.
    public boolean blocking() {
        return solid && !liquid;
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

    public String texturePath() {
        return texturePath;
    }

    public float specularRed() {
        return specularRed;
    }

    public float specularGreen() {
        return specularGreen;
    }

    public float specularBlue() {
        return specularBlue;
    }

    public float shininess() {
        return shininess;
    }

    public float emissiveRed() {
        return emissiveRed;
    }

    public float emissiveGreen() {
        return emissiveGreen;
    }

    public float emissiveBlue() {
        return emissiveBlue;
    }

    public float emissiveIntensity() {
        return emissiveIntensity;
    }

    @Override
    public String toString() {
        return name;
    }

    // --- Регистрация ---

    private static Builder builder(String name, int id) {
        return new Builder(name, id);
    }

    /**
     * Пошаговое описание блока. Значения по умолчанию заданы так, чтобы
     * новый тип можно было объявить одной строкой.
     */
    private static final class Builder {
        private final String name;
        private final int id;

        private boolean solid = true;
        private boolean liquid;
        private float red = 1.0f;
        private float green = 1.0f;
        private float blue = 1.0f;
        private String texturePath;
        private float specularRed = 0.1f;
        private float specularGreen = 0.1f;
        private float specularBlue = 0.1f;
        private float shininess = 16.0f;
        private float emissiveRed;
        private float emissiveGreen;
        private float emissiveBlue;
        private float emissiveIntensity;

        private Builder(String name, int id) {
            if (id < 0 || id > 255) {
                throw new IllegalArgumentException("Block id must fit in a byte: " + id);
            }
            this.name = name;
            this.id = id;
        }

        Builder notSolid() {
            solid = false;
            return this;
        }

        Builder liquid() {
            liquid = true;
            return this;
        }

        Builder color(float r, float g, float b) {
            red = r;
            green = g;
            blue = b;
            return this;
        }

        // Путь к PNG/JPG внутри resources, например "textures/blocks/stone.png".
        Builder texture(String path) {
            texturePath = path;
            return this;
        }

        // Цвет блика и его резкость — те же параметры, что у материала.
        Builder lighting(float specularR, float specularG, float specularB, float shininess) {
            this.specularRed = specularR;
            this.specularGreen = specularG;
            this.specularBlue = specularB;
            this.shininess = shininess;
            return this;
        }

        Builder emissive(float r, float g, float b, float intensity) {
            emissiveRed = r;
            emissiveGreen = g;
            emissiveBlue = b;
            emissiveIntensity = intensity;
            return this;
        }

        BlockType build() {
            if (BY_ID.containsKey(id)) {
                throw new IllegalArgumentException("Duplicate block id: " + id);
            }
            if (BY_NAME.containsKey(name)) {
                throw new IllegalArgumentException("Duplicate block name: " + name);
            }
            BlockType type = new BlockType(this);
            REGISTRY.add(type);
            BY_ID.put(id, type);
            BY_NAME.put(name, type);
            return type;
        }
    }
}
