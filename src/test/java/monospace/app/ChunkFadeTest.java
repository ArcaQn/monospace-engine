package monospace.app;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Проверки проявления чанков: яркость растёт от начальной до обычной.
 */
class ChunkFadeTest {

    @Test
    void startsDarkAndEndsFullyLit() {
        assertEquals(0.2f, ChunkFade.tint(0.0f, 0.5f, 0.2f), 1.0e-6f);
        assertEquals(1.0f, ChunkFade.tint(0.5f, 0.5f, 0.2f), 1.0e-6f);
        assertEquals(1.0f, ChunkFade.tint(10.0f, 0.5f, 0.2f), 1.0e-6f);
    }

    @Test
    void brightnessGrowsMonotonically() {
        float previous = ChunkFade.tint(0.0f, 0.5f, 0.2f);
        for (int step = 1; step <= 10; step++) {
            float current = ChunkFade.tint(step * 0.05f, 0.5f, 0.2f);
            assertEquals(true, current >= previous);
            previous = current;
        }
    }

    @Test
    void disabledFadeReturnsFullBrightness() {
        assertEquals(1.0f, ChunkFade.tint(0.0f, 0.0f, 0.2f), 1.0e-6f);
    }

    @Test
    void negativeAgeIsClampedToStart() {
        assertEquals(0.2f, ChunkFade.tint(-1.0f, 0.5f, 0.2f), 1.0e-6f);
    }

    @Test
    void rebuildKeepsBrightnessOfFadedChunk() {
        // Уже проявившийся чанк после пересборки остаётся ярким, а не темнеет.
        assertEquals(1.0f, ChunkFade.rebuildTint(false, null, 0.5f, 0.2f), 1.0e-6f);
    }

    @Test
    void rebuildContinuesFadeInProgress() {
        // Чанк, который ещё проявляется, продолжает с того же места.
        assertEquals(0.6f, ChunkFade.rebuildTint(false, 0.25f, 0.5f, 0.2f), 1.0e-6f);
    }

    @Test
    void newChunkStartsDark() {
        assertEquals(0.2f, ChunkFade.rebuildTint(true, null, 0.5f, 0.2f), 1.0e-6f);
    }

    @Test
    void rebuildWithDisabledFadeIsAlwaysBright() {
        assertEquals(1.0f, ChunkFade.rebuildTint(true, null, 0.0f, 0.2f), 1.0e-6f);
        assertEquals(1.0f, ChunkFade.rebuildTint(false, null, 0.0f, 0.2f), 1.0e-6f);
    }
}
