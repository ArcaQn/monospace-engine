package monospace.gfx;

import monospace.world.BlockType;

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
