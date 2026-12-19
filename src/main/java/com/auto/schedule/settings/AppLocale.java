package com.auto.schedule.settings;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;

import java.util.Locale;

/**
 * Локалізація ресурсів застосунку відповідно до вибраної в налаштуваннях
 * мови. Не залежить від системної мови пристрою.
 */
public final class AppLocale {

  private static final Locale UKRAINIAN = new Locale("uk", "UA");
  private static final Locale ENGLISH = Locale.ENGLISH;

  private AppLocale() {
  }

  /**
   * @param language вибрана мова інтерфейсу
   * @return локаль для форматування дат, місяців і днів тижня
   */
  public static Locale localeFor(Language language) {
    return language == Language.ENGLISH ? ENGLISH : UKRAINIAN;
  }

  /**
   * Застосовує вибрану мову до копії конфігурації.
   *
   * @param source   початкова конфігурація
   * @param language вибрана мова інтерфейсу
   * @return нова конфігурація з відповідною локаллю
   */
  public static Configuration apply(Configuration source, Language language) {
    Configuration config = new Configuration(source);
    Locale locale = localeFor(language);
    config.setLocale(locale);
    config.setLocales(new LocaleList(locale));
    return config;
  }

  /**
   * Повертає контекст із ресурсами вибраної мови.
   *
   * <p>Потрібен для фонових компонентів (наприклад, нагадувань), які
   * працюють з application context і не успадковують локаль Activity.</p>
   */
  public static Context localize(Context context) {
    if (context == null) {
      return null;
    }
    Language language = SettingsStore.getLanguage(context);
    Configuration config = apply(
        context.getResources().getConfiguration(), language);
    return context.createConfigurationContext(config);
  }
}
