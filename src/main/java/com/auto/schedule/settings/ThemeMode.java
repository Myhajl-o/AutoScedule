package com.auto.schedule.settings;

/**
 * Тема оформлення застосунку.
 *
 * <p>Зберігається у налаштуваннях коротким стабільним кодом.</p>
 */
public enum ThemeMode {

  /** Світла тема (типова). */
  LIGHT("light"),

  /** Темна тема. */
  DARK("dark");

  private final String code;

  ThemeMode(String code) {
    this.code = code;
  }

  /** @return код для збереження в налаштуваннях */
  public String code() {
    return code;
  }

  /**
   * Читає тему зі збереженого коду.
   *
   * <p>Невідомі, порожні або {@code null} значення трактуються як типова
   * світла тема.</p>
   */
  public static ThemeMode fromStorage(String value) {
    if (value == null) {
      return LIGHT;
    }
    String normalized = value.trim();
    for (ThemeMode mode : values()) {
      if (mode.code.equalsIgnoreCase(normalized)) {
        return mode;
      }
    }
    return LIGHT;
  }

  /** @return протилежна тема (для круглої кнопки перемикання) */
  public ThemeMode toggle() {
    return this == LIGHT ? DARK : LIGHT;
  }
}
