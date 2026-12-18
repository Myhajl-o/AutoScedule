package com.auto.schedule.data;

import com.auto.schedule.constants.Constants;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Діапазон дат, за який запитується розклад.
 *
 * <p>Обидві межі включні. Клас є незмінним контейнером: його зручно
 * передавати між {@link RetrieveSchedule}, {@link GetDataSchedule} і
 * {@link HttpSchedule}, а також форматувати дати у вигляді, який очікує
 * форма сервера ({@code dd.MM.yyyy}).</p>
 *
 * <p>Клас не залежить від Android API, тому його можна перевіряти
 * звичайними JUnit-тестами.</p>
 */
public final class ScheduleRange {

  /** Кількість календарних днів у типовому діапазоні. */
  public static final int DEFAULT_DAYS = 7;

  private static final DateTimeFormatter SERVER_DATE =
      DateTimeFormatter.ofPattern("dd.MM.yyyy");

  /** Початкова дата діапазону (включно). */
  public final LocalDate start;

  /** Кінцева дата діапазону (включно). */
  public final LocalDate end;

  private ScheduleRange(LocalDate start, LocalDate end) {
    this.start = start;
    this.end = end;
  }

  /**
   * Створює діапазон із двох дат.
   *
   * @param start початкова дата (включно)
   * @param end   кінцева дата (включно)
   * @return діапазон {@code start .. end}
   * @throws IllegalArgumentException якщо дата не задана або {@code start > end}
   */
  public static ScheduleRange of(LocalDate start, LocalDate end) {
    if (start == null || end == null) {
      throw new IllegalArgumentException("Початкова й кінцева дати діапазону не задані");
    }
    if (start.isAfter(end)) {
      throw new IllegalArgumentException(
          "Початкова дата не може бути пізніше кінцевої: " + start + " > " + end);
    }
    return new ScheduleRange(start, end);
  }

  /**
   * Типовий діапазон: сім днів починаючи зі сьогодні, тобто
   * {@code [today, today + 7)}.
   *
   * @return діапазон {@code today .. today + 6}
   */
  public static ScheduleRange current() {
    return current(LocalDate.now(Constants.UNIVERSITY_ZONE));
  }

  /**
   * Типовий діапазон для вказаного «сьогодні»: сім днів починаючи з
   * {@code today}, тобто {@code [today, today + 7)}.
   *
   * @param today поточна дата
   * @return діапазон {@code today .. today + 6}
   */
  public static ScheduleRange current(LocalDate today) {
    if (today == null) {
      throw new IllegalArgumentException("Поточна дата не задана");
    }
    return of(today, today.plusDays(DEFAULT_DAYS - 1));
  }

  /**
   * Діапазон з однієї дати.
   *
   * @param day потрібна дата
   * @return діапазон {@code day .. day}
   */
  public static ScheduleRange forDay(LocalDate day) {
    if (day == null) {
      throw new IllegalArgumentException("Дата розкладу не задана");
    }
    return of(day, day);
  }

  /**
   * Розширює базовий діапазон так, щоб він містив вказаний день.
   *
   * @param base базовий діапазон; може бути {@code null}
   * @param day  день, який обов'язково має потрапити в результат
   * @return діапазон, що містить і {@code base}, і {@code day}
   */
  public static ScheduleRange covering(ScheduleRange base, LocalDate day) {
    if (day == null) {
      throw new IllegalArgumentException("Дата розкладу не задана");
    }
    if (base == null) {
      return forDay(day);
    }
    LocalDate start = day.isBefore(base.start) ? day : base.start;
    LocalDate end = day.isAfter(base.end) ? day : base.end;
    return of(start, end);
  }

  /** @return початкова дата у форматі сервера {@code dd.MM.yyyy} */
  public String startText() {
    return SERVER_DATE.format(start);
  }

  /** @return кінцева дата у форматі сервера {@code dd.MM.yyyy} */
  public String endText() {
    return SERVER_DATE.format(end);
  }

  /**
   * @return текст для інтерфейсу: одна дата або {@code start-end}
   *         без пробілів
   */
  public String displayText() {
    return start.equals(end) ? startText() : startText() + "-" + endText();
  }

  /** @return кількість календарних днів у діапазоні включно */
  public int days() {
    return (int) ChronoUnit.DAYS.between(start, end) + 1;
  }

  /**
   * @param day дата для перевірки
   * @return {@code true}, якщо дата входить у діапазон включно
   */
  public boolean contains(LocalDate day) {
    return day != null && !day.isBefore(start) && !day.isAfter(end);
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof ScheduleRange)) {
      return false;
    }
    ScheduleRange range = (ScheduleRange) other;
    return start.equals(range.start) && end.equals(range.end);
  }

  @Override
  public int hashCode() {
    return Objects.hash(start, end);
  }

  @Override
  public String toString() {
    return startText() + " - " + endText();
  }
}
