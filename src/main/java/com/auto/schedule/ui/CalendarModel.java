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
import java.util.TreeSet;

/**
 * Дані для календаря повноекранного розкладу.
 *
 * <p>Клас не залежить від Android: його можна перевіряти звичайними
 * JUnit-тестами. У звичайному режимі показуються лише місяці, у днях яких
 * є заняття, а в режимі вибору діапазону — весь навчальний рік
 * (вересень–червень).</p>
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
   * Повертає місяць найранішого дня з парами, не завантажуючи розклад.
   *
   * @param lessonDays дні з парами; може бути {@code null}
   * @param fallback   дата, місяць якої повертається, якщо днів немає
   * @return місяць найранішої дати з {@code lessonDays} або місяць {@code fallback}
   */
  public static YearMonth firstMonth(Set<LocalDate> lessonDays, LocalDate fallback) {
    LocalDate earliest = null;
    if (lessonDays != null) {
      for (LocalDate day : lessonDays) {
        if (day != null && (earliest == null || day.isBefore(earliest))) {
          earliest = day;
        }
      }
    }
    return YearMonth.from(earliest == null ? fallback : earliest);
  }

  /**
   * @param lessonDays дні з парами
   * @return відсортовані унікальні місяці, у яких є хоча б один день із парами
   */
  public static List<YearMonth> monthsWithLessons(Set<LocalDate> lessonDays) {
    Set<YearMonth> months = new TreeSet<>();
    if (lessonDays != null) {
      for (LocalDate day : lessonDays) {
        if (day != null) {
          months.add(YearMonth.from(day));
        }
      }
    }
    return new ArrayList<>(months);
  }

  /**
   * Місяці навчального року для вибору дати: вересень–червень.
   *
   * <p>Для січня–червня це вересень попереднього року, для липня–серпня —
   * вересень поточного (наступний навчальний рік).</p>
   *
   * @param reference будь-яка дата навчального року
   * @return десять місяців від вересня до червня
   */
  public static List<YearMonth> academicMonths(LocalDate reference) {
    LocalDate date = reference == null ? LocalDate.now() : reference;
    int year = date.getYear();
    int month = date.getMonthValue();
    int startYear;
    if (month >= 9) {
      startYear = year;
    } else if (month <= 6) {
      startYear = year - 1;
    } else {
      startYear = year;
    }

    List<YearMonth> months = new ArrayList<>(10);
    for (int offset = 0; offset < 10; offset++) {
      months.add(YearMonth.of(startYear, 9).plusMonths(offset));
    }
    return Collections.unmodifiableList(months);
  }

  /**
   * Чи можна натиснути дату в режимі вибору.
   *
   * <p>До підтвердження початку доступні всі дати. Після підтвердження
   * дати до початкової стають недоступними, а сама початкова дата
   * залишається клікабельною (щоб можна було вибрати один день).</p>
   *
   * @param date        дата клітинки
   * @param start       підтверджена початкова дата; може бути {@code null}
   * @param choosingEnd {@code true}, якщо вже вибирається кінцева дата
   */
  public static boolean isPickerDateClickable(LocalDate date, LocalDate start,
      boolean choosingEnd) {
    if (date == null) {
      return false;
    }
    if (!choosingEnd || start == null) {
      return true;
    }
    return !date.isBefore(start);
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
