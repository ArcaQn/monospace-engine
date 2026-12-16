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

    /**
     * Яркость чанка при пересборке геометрии (например, после установки блока).
     *
     * Пересборка — не загрузка: уже проявившийся чанк должен остаться полностью
     * ярким, а не начинать проявление заново, иначе он мигает на каждом блоке.
     *
     * @param isNew новый чанк (загружен только что)
     * @param age   возраст проявления или null, если чанк уже проявился
     */
    static float rebuildTint(boolean isNew, Float age, float duration, float from) {
        if (duration <= 0.0f) {
            return 1.0f;
        }
        if (isNew) {
            return from;
        }
        return age == null ? 1.0f : tint(age, duration, from);
    }
}
