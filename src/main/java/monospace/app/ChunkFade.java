package monospace.app;

/**
 * Появление чанка: сразу после загрузки он затемнён и плавно проявляется.
 *
 * Это не украшение: чанк появляется в кадре целиком, и без затемнения виден
 * резкий «скачок» геометрии на границе радиуса подгрузки. Плавное проявление
 * сглаживает этот момент.
 */
final class ChunkFade {

    private ChunkFade() {
    }

    /**
     * @param age      сколько секунд прошло с загрузки чанка
     * @param duration длительность проявления; 0 — эффект выключен
     * @param from     начальная яркость (например, 0.2)
     * @return яркость объекта в диапазоне from..1
     */
    static float tint(float age, float duration, float from) {
        if (duration <= 0.0f) {
            return 1.0f;
        }
        float progress = Math.min(Math.max(age, 0.0f) / duration, 1.0f);
        return from + (1.0f - from) * progress;
    }
}
