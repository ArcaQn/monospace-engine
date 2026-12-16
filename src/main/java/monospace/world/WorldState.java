package monospace.world;

import monospace.camera.PlayerPose;

/**
 * Небольшое состояние мира, которое переживает выгрузку:
 * последняя поза игрока и признак посещения. Чанки и меши сюда не входят.
 */
public final class WorldState {

    private final String worldId;
    private PlayerPose lastPose;
    private boolean visited;

    public WorldState(String worldId) {
        this.worldId = worldId;
    }

    public String worldId() {
        return worldId;
    }

    public PlayerPose lastPose() {
        return lastPose;
    }

    public void setLastPose(PlayerPose lastPose) {
        this.lastPose = lastPose;
    }

    public boolean visited() {
        return visited;
    }

    public void markVisited() {
        visited = true;
    }
}
