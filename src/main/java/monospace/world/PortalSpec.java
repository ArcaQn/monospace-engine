package monospace.world;

/**
 * Описание портала из JSON. blockX/blockZ задают колонку, blockY можно
 * не указывать — тогда портал ставится на поверхность генератора.
 */
public record PortalSpec(String id, int x, int z, Integer y,
                         String targetWorld, String targetPortal,
                         SpawnSpec targetSpawn,
                         float targetYaw, float targetPitch,
                         boolean restoreLastPosition) {
}
