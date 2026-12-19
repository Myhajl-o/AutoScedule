package com.auto.schedule.settings;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Збереження налаштувань застосунку в окремому файлі SharedPreferences.
 *
 * <p>Використовується власний файл {@code auto_schedule_settings}, щоб не
 * зачіпати існуючі сховища розкладу та профілю. Читання ніколи не кидає
 * винятків: пошкоджені або відсутні значення замінюються типовими.</p>
 */
public final class SettingsStore {

  /** Назва окремого файлу налаштувань. */
  static final String PREFS_NAME = "auto_schedule_settings";

  /** Ключ прапорця нагадувань. */
  static final String KEY_NOTIFICATIONS_ENABLED = "notifications_enabled";

  /** Ключ теми оформлення. */
  static final String KEY_THEME = "theme";

  /** Ключ мови інтерфейсу. */
  static final String KEY_LANGUAGE = "language";

  private SettingsStore() {
  }

  /**
   * Завантажує налаштування.
   *
   * @param context будь-який контекст; {@code null} дає типові налаштування
   * @return збережені або типові налаштування
   */
  public static AppSettings load(Context context) {
    SharedPreferences prefs = prefs(context);
    if (prefs == null) {
      return AppSettings.defaults();
    }

    boolean notifications = readBoolean(prefs, KEY_NOTIFICATIONS_ENABLED, true);
    ThemeMode theme = ThemeMode.fromStorage(readString(prefs, KEY_THEME));
    Language language = Language.fromStorage(readString(prefs, KEY_LANGUAGE));
    return new AppSettings(notifications, theme, language);
  }

  /**
   * Зберігає всі налаштування.
   *
   * @param context  будь-який контекст; {@code null} ігнорується
   * @param settings налаштування; {@code null} замінюється типовими
   */
  public static void save(Context context, AppSettings settings) {
    SharedPreferences prefs = prefs(context);
    if (prefs == null) {
      return;
    }

    AppSettings value = settings == null ? AppSettings.defaults() : settings;
    try {
      prefs.edit()
          .putBoolean(KEY_NOTIFICATIONS_ENABLED, value.isNotificationsEnabled())
          .putString(KEY_THEME, value.getTheme().code())
          .putString(KEY_LANGUAGE, value.getLanguage().code())
          .apply();
    } catch (RuntimeException ignored) {
      // Недоступні налаштування не повинні зривати роботу застосунку.
    }
  }

  /** @return {@code true}, якщо нагадування увімкнено (типово) */
  public static boolean isNotificationsEnabled(Context context) {
    return load(context).isNotificationsEnabled();
  }

  /** Вмикає або вимикає нагадування, зберігаючи решту налаштувань. */
  public static void setNotificationsEnabled(Context context, boolean enabled) {
    save(context, load(context).withNotificationsEnabled(enabled));
  }

  /** @return збережена тема (типово світла) */
  public static ThemeMode getTheme(Context context) {
    return load(context).getTheme();
  }

  /** Змінює тему, зберігаючи решту налаштувань. */
  public static void setTheme(Context context, ThemeMode theme) {
    save(context, load(context).withTheme(theme));
  }

  /** @return збережена мова (типово українська) */
  public static Language getLanguage(Context context) {
    return load(context).getLanguage();
  }

  /** Змінює мову, зберігаючи решту налаштувань. */
  public static void setLanguage(Context context, Language language) {
    save(context, load(context).withLanguage(language));
  }

  private static SharedPreferences prefs(Context context) {
    if (context == null) {
      return null;
    }
    try {
      Context app = context.getApplicationContext();
      Context target = app == null ? context : app;
      return target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    } catch (RuntimeException e) {
      return null;
    }
  }

  private static boolean readBoolean(SharedPreferences prefs, String key,
      boolean defaultValue) {
    try {
      return prefs.getBoolean(key, defaultValue);
    } catch (RuntimeException e) {
      return defaultValue;
    }
  }

  private static String readString(SharedPreferences prefs, String key) {
    try {
      return prefs.getString(key, null);
    } catch (RuntimeException e) {
      return null;
    }
  }
}
