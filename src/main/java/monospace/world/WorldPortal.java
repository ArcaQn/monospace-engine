package monospace.world;

import monospace.world.block.BlockPos;

/**
 * Портал, уже привязанный к конкретному блоку мира.
 * targetPortal — id портала в целевом мире; через него можно вернуться.
 */
public record WorldPortal(String id, BlockPos block,
                          String targetWorld, String targetPortal,
                          SpawnSpec targetSpawn,
                          float targetYaw, float targetPitch,
                          boolean restoreLastPosition) {
}
