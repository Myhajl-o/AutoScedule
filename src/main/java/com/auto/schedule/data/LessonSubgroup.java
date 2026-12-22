package com.auto.schedule.data;

import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Фільтрує заняття за навчальною підгрупою.
 *
 * <p>Сервер позначає належність пари до підгрупи в полі групи як
 * {@code (підгр. 1)} або {@code (підгр. 2)}. Пари без такої позначки
 * (лекції, потоки, загальні заняття) стосуються всіх підгруп і завжди
 * залишаються. Якщо підгрупу не вибрано, список не змінюється.</p>
 */
public final class LessonSubgroup {

  /** Підгрупу не вибрано — показувати всі заняття. */
  public static final int ALL = 0;

  /** Перша навчальна підгрупа. */
  public static final int FIRST = 1;

  /** Друга навчальна підгрупа. */
  public static final int SECOND = 2;

  /** Позначка підгрупи в описі заняття: {@code (підгр. 1)}. */
  private static final Pattern MARKER = Pattern.compile(
      "підгр\\.?\\s*(\\d+)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

  private LessonSubgroup() {
    // утилітарний клас
  }

  /**
   * Нормалізує номер підгрупи для збереження та фільтрації.
   *
   * @param subgroup номер підгрупи
   * @return {@link #FIRST}, {@link #SECOND} або {@link #ALL} для будь-якого іншого значення
   */
  public static int normalize(int subgroup) {
    return subgroup == FIRST || subgroup == SECOND ? subgroup : ALL;
  }

  /**
   * Розбирає збережений номер підгрупи.
   *
   * @param value рядок із даних користувача; може бути {@code null}
   * @return {@link #FIRST}, {@link #SECOND} або {@link #ALL}
   */
  public static int parse(String value) {
    if (value == null) {
      return ALL;
    }
    String trimmed = value.trim();
    if ("1".equals(trimmed)) {
      return FIRST;
    }
    if ("2".equals(trimmed)) {
      return SECOND;
    }
    return ALL;
  }

  /**
   * Витягує всі номери підгруп, явно вказані в тексті.
   *
   * @param value поле групи або назва заняття; може бути {@code null}
   * @return унікальні номери підгруп у порядку появи; порожня множина, якщо позначок немає
   */
  public static Set<Integer> markers(String value) {
    if (value == null || value.isEmpty()) {
      return Collections.emptySet();
    }
    Matcher matcher = MARKER.matcher(value);
    Set<Integer> result = null;
    while (matcher.find()) {
      try {
        int subgroup = Integer.parseInt(matcher.group(1));
        if (subgroup > 0) {
          if (result == null) {
            result = new LinkedHashSet<>();
          }
          result.add(subgroup);
        }
      } catch (NumberFormatException ignored) {
        // Некоректне число в позначці не впливає на фільтрацію.
      }
    }
    return result == null ? Collections.<Integer>emptySet() : result;
  }

  /**
   * Перевіряє, чи належить заняття вибраній підгрупі.
   *
   * @param lesson   заняття; може бути {@code null}
   * @param subgroup вибрана підгрупа; {@link #ALL} — без фільтра
   * @return {@code true}, якщо заняття залишається у розкладі
   */
  public static boolean matches(Lesson lesson, int subgroup) {
    int selected = normalize(subgroup);
    if (selected == ALL) {
      return true;
    }
    if (lesson == null) {
      return false;
    }
    Set<Integer> markers = new LinkedHashSet<>(markers(lesson.group));
    markers.addAll(markers(lesson.subject));
    return markers.isEmpty() || markers.contains(selected);
  }

  /**
   * Фільтрує всі дні розкладу за вибраною підгрупою.
   *
   * <p>Зберігає дні та їхній час оновлення навіть тоді, коли після
   * фільтрації в день не залишилося занять.</p>
   *
   * @param days     дні розкладу; може бути {@code null}
   * @param subgroup вибрана підгрупа; {@link #ALL} — без фільтра
   * @return нова колекція днів із відфільтрованими заняттями
   */
  public static List<Schedule> filterBySubgroup(List<Schedule> days, int subgroup) {
    List<Schedule> result = new ArrayList<>();
    if (days == null) {
      return result;
    }
    int selected = normalize(subgroup);
    if (selected == ALL) {
      result.addAll(days);
      return result;
    }
    for (Schedule day : days) {
      if (day == null) {
        continue;
      }
      List<Lesson> lessons = new ArrayList<>();
      if (day.sched != null) {
        for (Lesson lesson : day.sched) {
          if (matches(lesson, selected)) {
            lessons.add(lesson);
          }
        }
      }
      result.add(new Schedule(day.updateTime, lessons));
    }
    return result;
  }
}
