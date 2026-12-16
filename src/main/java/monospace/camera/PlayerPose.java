package monospace.camera;

/**
 * Поза игрока в конкретном мире: положение глаз и углы взгляда.
 * Хранится в состоянии мира, чтобы после перехода вернуться в ту же точку.
 */
public record PlayerPose(float x, float y, float z, float yaw, float pitch) {
}
