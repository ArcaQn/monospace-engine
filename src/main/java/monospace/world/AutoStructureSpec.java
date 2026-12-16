package monospace.world;

/**
 * Автоматическое размещение сохранённого шаблона по миру.
 * spacing — размер ячейки сетки, chance — вероятность появления в ячейке.
 */
public record AutoStructureSpec(String template, int spacing, float chance) {
}
