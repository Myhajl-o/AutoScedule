package com.auto.schedule.settings;

/**
 * Мова інтерфейсу застосунку.
 *
 * <p>Зберігається у налаштуваннях коротким стабільним кодом, щоб значення
 * не залежало від назви константи enum.</p>
 */
public enum Language {

  /** Українська мова (типова). */
  UKRAINIAN("uk"),

  /** Англійська мова. */
  ENGLISH("en");

  private final String code;

  Language(String code) {
    this.code = code;
  }

  /** @return код для збереження в налаштуваннях */
  public String code() {
    return code;
  }

  /**
   * Читає мову зі збереженого коду.
   *
   * <p>Невідомі, порожні або {@code null} значення трактуються як типова
   * українська мова.</p>
   */
  public static Language fromStorage(String value) {
    if (value == null) {
      return UKRAINIAN;
    }
    String normalized = value.trim();
    for (Language language : values()) {
      if (language.code.equalsIgnoreCase(normalized)) {
        return language;
      }
    }
    return UKRAINIAN;
  }

  /** @return протилежна мова (для кнопки «Укр/Eng») */
  public Language toggle() {
    return this == UKRAINIAN ? ENGLISH : UKRAINIAN;
  }
}
