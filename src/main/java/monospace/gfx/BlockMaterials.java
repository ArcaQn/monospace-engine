package monospace.gfx;

import monospace.world.block.BlockType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Превращает описание блока в материал.
 *
 * Единственное место, где параметры блока (цвет, текстура, блик, излучение)
 * становятся материалом сцены. Раньше это делалось в двух классах по-разному;
 * теперь правило одно, и новый тип блока не требует правок в рендеринге.
 */
public final class BlockMaterials {

    private BlockMaterials() {
    }

    // Материал для каждого твёрдого типа блока: воздух рисовать нечем.
    public static Map<BlockType, Material> createAll() {
        Map<BlockType, Material> materials = new LinkedHashMap<>();
        for (BlockType type : BlockType.values()) {
            if (type.solid()) {
                materials.put(type, create(type));
            }
        }
        return materials;
    }

    public static Material create(BlockType type) {
        Material material = new Material()
                .setColor(type.red(), type.green(), type.blue())
                .setSpecular(type.specularRed(), type.specularGreen(), type.specularBlue())
                .setShininess(type.shininess())
                .setEmissive(type.emissiveRed(), type.emissiveGreen(), type.emissiveBlue(),
                        type.emissiveIntensity());

        Texture texture = ProceduralTextures.create(type);
        if (texture != null) {
            material.setTexture(texture);
        }
        return material;
    }
}
