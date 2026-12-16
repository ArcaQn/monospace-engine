package monospace.world;

/**
 * Точка появления в мире. Если y не задан, высота вычисляется по поверхности
 * генератора. Координаты — мировые, положение — ноги игрока.
 */
public record SpawnSpec(int x, int z, Integer y, float yaw, float pitch) {
}
