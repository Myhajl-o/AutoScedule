package com.auto.schedule.settings;

import java.util.Objects;

/**
 * Незмінний знімок налаштувань застосунку.
 *
 * <p>Клас не залежить від Android, тому його легко тестувати без
 * емулятора. Будь-яка зміна повертає новий об'єкт через методи
 * {@code with*}.</p>
 */
public final class AppSettings {

  private final boolean notificationsEnabled;
  private final ThemeMode theme;
  private final Language language;

  public AppSettings(boolean notificationsEnabled, ThemeMode theme, Language language) {
    this.notificationsEnabled = notificationsEnabled;
    this.theme = theme == null ? ThemeMode.LIGHT : theme;
    this.language = language == null ? Language.UKRAINIAN : language;
  }

  /** @return типові налаштування: нагадування увімкнено, світла тема, українська мова */
  public static AppSettings defaults() {
    return new AppSettings(true, ThemeMode.LIGHT, Language.UKRAINIAN);
  }

  public boolean isNotificationsEnabled() {
    return notificationsEnabled;
  }

  public ThemeMode getTheme() {
    return theme;
  }

  public Language getLanguage() {
    return language;
  }

  /** @return нові налаштування з іншим прапорцем нагадувань */
  public AppSettings withNotificationsEnabled(boolean enabled) {
    return new AppSettings(enabled, theme, language);
  }

  /** @return нові налаштування з іншою темою; {@code null} скидається до типової */
  public AppSettings withTheme(ThemeMode newTheme) {
    return new AppSettings(notificationsEnabled,
        newTheme == null ? ThemeMode.LIGHT : newTheme, language);
  }

  /** @return нові налаштування з іншою мовою; {@code null} скидається до типової */
  public AppSettings withLanguage(Language newLanguage) {
    return new AppSettings(notificationsEnabled, theme,
        newLanguage == null ? Language.UKRAINIAN : newLanguage);
  }

  /** @return нові налаштування з протилежною мовою */
  public AppSettings toggleLanguage() {
    return withLanguage(language.toggle());
  }

  /** @return нові налаштування з протилежною темою */
  public AppSettings toggleTheme() {
    return withTheme(theme.toggle());
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (!(obj instanceof AppSettings)) {
      return false;
    }
    AppSettings other = (AppSettings) obj;
    return notificationsEnabled == other.notificationsEnabled
        && theme == other.theme
        && language == other.language;
  }

  @Override
  public int hashCode() {
    return Objects.hash(notificationsEnabled, theme, language);
  }

  @Override
  public String toString() {
    return "AppSettings{"
        + "notificationsEnabled=" + notificationsEnabled
        + ", theme=" + theme
        + ", language=" + language
        + '}';
  }
}
