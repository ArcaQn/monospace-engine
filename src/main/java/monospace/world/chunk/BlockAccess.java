package monospace.world.chunk;

import monospace.world.BlockType;

/**
 * Доступ к блоку по мировым координатам.
 *
 * Нужен, чтобы построение геометрии не зависело от того, загружен ли соседний
 * чанк: менеджер отвечает по загруженным чанкам, а для остальных — по правилам
 * генерации. Благодаря этому грани на стыках чанков не появляются и не исчезают
 * при подгрузке соседей.
 */
@FunctionalInterface
public interface BlockAccess {

    BlockType blockAt(int worldX, int worldY, int worldZ);
}
