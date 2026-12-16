package com.auto.schedule.model;

/**
 * Період, за який показується розклад у вкладці «Календар».
 */
public enum SchedulePeriod {

  /** Тиждень від сьогодні до сьогодні + 6. */
  WEEK,

  /** Лише сьогоднішній день. */
  DAY,

  /** Діапазон, вибраний користувачем у календарі. */
  CUSTOM;

  /**
   * Відновлює період зі збереженого імені.
   *
   * @param value збережене значення; може бути {@code null}
   * @return відповідний період або {@link #WEEK}, якщо значення відсутнє
   *         чи пошкоджене
   */
  public static SchedulePeriod fromName(String value) {
    if (value != null) {
      try {
        return SchedulePeriod.valueOf(value);
      } catch (IllegalArgumentException ignored) {
        // пошкоджене значення — повертаємо типовий період
      }
    }
    return WEEK;
  }
}
