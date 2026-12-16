package com.auto.schedule.ui;

import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Дані для календаря повноекранного розкладу.
 *
 * <p>Клас не залежить від Android: його можна перевіряти звичайними
 * JUnit-тестами. Календар показує два місяці, а активними вважаються лише
 * дні, для яких у завантаженому діапазоні дат є заняття.</p>
 */
public final class CalendarModel {

  private CalendarModel() {
    // утилітарний клас: лише статичні методи
  }

  /** @return дати, для яких у завантаженому розкладі є хоча б одна пара */
  public static Set<LocalDate> lessonDays(List<Schedule> days) {
    Set<LocalDate> result = new HashSet<>();
    if (days == null) {
      return result;
    }

    for (Schedule day : days) {
      if (day == null || day.sched == null || day.sched.isEmpty()) {
        continue;
      }
      for (Lesson lesson : day.sched) {
        if (lesson != null && lesson.startsAt != null) {
          result.add(lesson.startsAt.toLocalDate());
        }
      }
    }
    return result;
  }

  /**
   * Перший місяць календаря: місяць найранішої пари в розкладі.
   *
   * @param days     розклад за діапазон; може бути {@code null}
   * @param fallback дата, якщо в розкладі немає занять
   */
  public static YearMonth firstMonth(List<Schedule> days, LocalDate fallback) {
    LocalDate earliest = null;
    if (days != null) {
      for (Schedule day : days) {
        if (day == null || day.sched == null) {
          continue;
        }
        for (Lesson lesson : day.sched) {
          if (lesson == null || lesson.startsAt == null) {
            continue;
          }
          LocalDate date = lesson.startsAt.toLocalDate();
          if (earliest == null || date.isBefore(earliest)) {
            earliest = date;
          }
        }
      }
    }
    return YearMonth.from(earliest == null ? fallback : earliest);
  }

  /**
   * Будує клітинки місяця: сім колонок, понеділок перший.
   *
   * <p>Порожні клітинки на початку й у кінці мають {@code date == null}.</p>
   *
   * @param month      місяць
   * @param lessonDays дні з парами
   * @param today      сьогоднішня дата
   * @return клітинки в порядку сітки
   */
  public static List<Cell> month(YearMonth month, Set<LocalDate> lessonDays,
      LocalDate today) {
    List<Cell> cells = new ArrayList<>();
    int leading = month.atDay(1).getDayOfWeek().getValue() - 1;
    for (int i = 0; i < leading; i++) {
      cells.add(Cell.empty());
    }

    Set<LocalDate> active = lessonDays == null
        ? Collections.<LocalDate>emptySet()
        : lessonDays;
    for (int day = 1; day <= month.lengthOfMonth(); day++) {
      LocalDate date = month.atDay(day);
      cells.add(new Cell(date, active.contains(date), date.equals(today)));
    }

    while (cells.size() % 7 != 0) {
      cells.add(Cell.empty());
    }
    return cells;
  }

  /** Одна клітинка календаря. */
  public static final class Cell {

    /** Дата або {@code null} для порожньої клітинки. */
    public final LocalDate date;
    public final boolean hasLessons;
    public final boolean today;

    Cell(LocalDate date, boolean hasLessons, boolean today) {
      this.date = date;
      this.hasLessons = hasLessons;
      this.today = today;
    }

    static Cell empty() {
      return new Cell(null, false, false);
    }

    public boolean isEmpty() {
      return date == null;
    }
  }
}
