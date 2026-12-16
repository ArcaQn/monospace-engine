package monospace.model;

import monospace.gfx.Material;
import monospace.gfx.MeshData;

import java.util.ArrayList;
import java.util.List;

/**
 * Результат загрузки модели: список сеток (CPU-данные), материалов
 * и привязка каждой сетки к своему материалу по индексу.
 * Материалы общие для всех сеток, которые на них ссылаются.
 */
public class Model {
    public final List<MeshData> meshes = new ArrayList<>();
    public final List<Material> materials = new ArrayList<>();
    public final List<Integer> meshMaterialIndices = new ArrayList<>();
}
