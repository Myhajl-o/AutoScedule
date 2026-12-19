package com.auto.schedule.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Тести моделі налаштувань та розбору збережених значень. */
public class AppSettingsTest {

  @Test
  public void defaultsAreExpected() {
    AppSettings defaults = AppSettings.defaults();
    assertTrue(defaults.isNotificationsEnabled());
    assertEquals(ThemeMode.LIGHT, defaults.getTheme());
    assertEquals(Language.UKRAINIAN, defaults.getLanguage());
  }

  @Test
  public void constructorNormalizesNullsToDefaults() {
    AppSettings settings = new AppSettings(false, null, null);
    assertFalse(settings.isNotificationsEnabled());
    assertEquals(ThemeMode.LIGHT, settings.getTheme());
    assertEquals(Language.UKRAINIAN, settings.getLanguage());
  }

  @Test
  public void withMethodsReturnNewImmutableInstances() {
    AppSettings original = AppSettings.defaults();

    AppSettings noNotifications = original.withNotificationsEnabled(false);
    assertNotSame(original, noNotifications);
    assertTrue(original.isNotificationsEnabled());
    assertFalse(noNotifications.isNotificationsEnabled());
    assertEquals(original.getTheme(), noNotifications.getTheme());
    assertEquals(original.getLanguage(), noNotifications.getLanguage());

    AppSettings dark = original.withTheme(ThemeMode.DARK);
    assertNotSame(original, dark);
    assertEquals(ThemeMode.LIGHT, original.getTheme());
    assertEquals(ThemeMode.DARK, dark.getTheme());
    assertTrue(dark.isNotificationsEnabled());

    AppSettings english = original.withLanguage(Language.ENGLISH);
    assertNotSame(original, english);
    assertEquals(Language.UKRAINIAN, original.getLanguage());
    assertEquals(Language.ENGLISH, english.getLanguage());
    assertTrue(english.isNotificationsEnabled());
  }

  @Test
  public void withMethodsFallBackToDefaultsForNull() {
    AppSettings custom = new AppSettings(false, ThemeMode.DARK, Language.ENGLISH);

    AppSettings themeReset = custom.withTheme(null);
    assertEquals(ThemeMode.LIGHT, themeReset.getTheme());
    assertFalse(themeReset.isNotificationsEnabled());
    assertEquals(Language.ENGLISH, themeReset.getLanguage());

    AppSettings languageReset = custom.withLanguage(null);
    assertEquals(Language.UKRAINIAN, languageReset.getLanguage());
    assertFalse(languageReset.isNotificationsEnabled());
    assertEquals(ThemeMode.DARK, languageReset.getTheme());
  }

  @Test
  public void toggleHelpersSwitchOnlyTargetField() {
    AppSettings defaults = AppSettings.defaults();

    AppSettings toggledLanguage = defaults.toggleLanguage();
    assertEquals(Language.ENGLISH, toggledLanguage.getLanguage());
    assertEquals(Language.UKRAINIAN, toggledLanguage.toggleLanguage().getLanguage());
    assertEquals(ThemeMode.LIGHT, toggledLanguage.getTheme());

    AppSettings toggledTheme = defaults.toggleTheme();
    assertEquals(ThemeMode.DARK, toggledTheme.getTheme());
    assertEquals(ThemeMode.LIGHT, toggledTheme.toggleTheme().getTheme());
    assertEquals(Language.UKRAINIAN, toggledTheme.getLanguage());
  }

  @Test
  public void equalityHashCodeAndToString() {
    AppSettings first = new AppSettings(true, ThemeMode.DARK, Language.ENGLISH);
    AppSettings second = AppSettings.defaults()
        .withTheme(ThemeMode.DARK)
        .withLanguage(Language.ENGLISH);

    assertEquals(first, second);
    assertEquals(first.hashCode(), second.hashCode());

    AppSettings different = first.withNotificationsEnabled(false);
    assertNotEquals(first, different);
    assertFalse(first.equals(null));
    assertFalse(first.equals("not settings"));

    String text = first.toString();
    assertTrue(text.contains("true"));
    assertTrue(text.contains("DARK"));
    assertTrue(text.contains("ENGLISH"));
  }

  @Test
  public void languageStorageCodesAndParsing() {
    assertEquals("uk", Language.UKRAINIAN.code());
    assertEquals("en", Language.ENGLISH.code());

    assertSame(Language.UKRAINIAN, Language.fromStorage("uk"));
    assertSame(Language.ENGLISH, Language.fromStorage("en"));
    assertSame(Language.ENGLISH, Language.fromStorage(" EN "));
    assertSame(Language.UKRAINIAN, Language.fromStorage(null));
    assertSame(Language.UKRAINIAN, Language.fromStorage(""));
    assertSame(Language.UKRAINIAN, Language.fromStorage("   "));
    assertSame(Language.UKRAINIAN, Language.fromStorage("fr"));
    assertSame(Language.UKRAINIAN, Language.fromStorage("UKRAINIAN"));
  }

  @Test
  public void languageToggleBehavior() {
    assertSame(Language.ENGLISH, Language.UKRAINIAN.toggle());
    assertSame(Language.UKRAINIAN, Language.ENGLISH.toggle());
  }

  @Test
  public void themeStorageCodesAndParsing() {
    assertEquals("light", ThemeMode.LIGHT.code());
    assertEquals("dark", ThemeMode.DARK.code());

    assertSame(ThemeMode.LIGHT, ThemeMode.fromStorage("light"));
    assertSame(ThemeMode.DARK, ThemeMode.fromStorage("dark"));
    assertSame(ThemeMode.DARK, ThemeMode.fromStorage(" DARK "));
    assertSame(ThemeMode.LIGHT, ThemeMode.fromStorage(null));
    assertSame(ThemeMode.LIGHT, ThemeMode.fromStorage(""));
    assertSame(ThemeMode.LIGHT, ThemeMode.fromStorage("   "));
    assertSame(ThemeMode.LIGHT, ThemeMode.fromStorage("sepia"));
    assertSame(ThemeMode.LIGHT, ThemeMode.fromStorage("LIGHT"));
  }

  @Test
  public void themeToggleBehavior() {
    assertSame(ThemeMode.DARK, ThemeMode.LIGHT.toggle());
    assertSame(ThemeMode.LIGHT, ThemeMode.DARK.toggle());
  }
}
