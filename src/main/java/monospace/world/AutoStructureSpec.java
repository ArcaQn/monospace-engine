package monospace.world;

/**
 * Автоматическое размещение сохранённого шаблона.
 * Достаточно указать template; count и spacing — необязательные настройки.
 */
public record AutoStructureSpec(String template, int count, int spacing) {
}
