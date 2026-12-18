package com.auto.schedule.reminder;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;

/**
 * Правила вибору дня та часу оновлення розкладу.
 *
 * <p>Клас навмисно не залежить від Android API: усі методи працюють лише
 * з моделлю {@link Schedule} та {@code java.time}, тому їх можна покрити
 * звичайними JUnit-тестами.</p>
 */
public final class ReminderRules {

  /** Час тихого оновлення, якщо на сьогодні пар немає. */
  public static final int NO_LESSONS_HOUR = 16;

  /** Пауза після останньої пари: сервер має встигнути оновити розклад. */
  public static final int AFTER_LESSONS_DELAY_MINUTES = 5;

  private ReminderRules() {
    // утилітарний клас: лише статичні методи
  }

  /**
   * Визначає день, за який треба завантажити розклад.
   *
   * <p>Поки пари на сьогодні не закінчилися — сьогодні. Після останньої
   * пари (або після 16:00, якщо пар сьогодні немає) — наступний день.
   * Якщо у сховищі вже лежить наступний день, повертається саме він, щоб
   * повторне оновлення не поверталося до сьогодні.</p>
   *
   * @param known поточний розклад зі сховища; може бути {@code null}
   * @return день, за який треба завантажити розклад
   */
  public static LocalDate targetDay(Schedule known) {
    ZonedDateTime now = ZonedDateTime.now(Constants.UNIVERSITY_ZONE);
    return targetDay(known, now.toLocalDate(), now.toLocalTime());
  }

  /** Тестовий варіант {@link #targetDay(Schedule)} із явними датою й часом. */
  static LocalDate targetDay(Schedule known, LocalDate today, LocalTime time) {
    LocalDate storedDay = firstLessonDay(known);
    if (storedDay != null && storedDay.isAfter(today)) {
      // У сховищі вже наступний день — оновлюємо саме його.
      return storedDay;
    }

    ZonedDateTime lastEnd = lastLessonEndToday(known, today);
    boolean finished = lastEnd != null
        ? ZonedDateTime.of(today, time, Constants.UNIVERSITY_ZONE).isAfter(lastEnd)
        : !time.isBefore(LocalTime.of(NO_LESSONS_HOUR, 0));
    return finished ? today.plusDays(1) : today;
  }

  /**
   * Визначає день для нагадувань після ручного оновлення розкладу.
   *
   * <p>Спочатку застосовується звичайне правило «сьогодні/наступний день»,
   * але якщо у свіжому розкладі є пари на сьогодні, які ще не закінчилися,
   * день примусово лишається сьогоднішнім. Інакше нова пара, додана на
   * сервері вже після ранкових занять, не отримала б нагадування.</p>
   *
   * @param known          розклад зі сховища до оновлення; може бути {@code null}
   * @param todaySchedule свіжий розклад саме на сьогодні
   * @return день, за який треба планувати нагадування
   */
  public static LocalDate targetDayAfterRefresh(Schedule known, Schedule todaySchedule) {
    ZonedDateTime now = ZonedDateTime.now(Constants.UNIVERSITY_ZONE);
    return targetDayAfterRefresh(known, todaySchedule, now.toLocalDate(), now.toLocalTime());
  }

  /** Тестовий варіант {@link #targetDayAfterRefresh(Schedule, Schedule)}. */
  static LocalDate targetDayAfterRefresh(Schedule known, Schedule todaySchedule,
      LocalDate today, LocalTime time) {
    if (hasUnfinishedLessons(todaySchedule, today, time)) {
      return today;
    }
    return targetDay(known, today, time);
  }

  /** @return {@code true}, якщо на {@code day} є пара, яка ще не закінчилася */
  static boolean hasUnfinishedLessons(Schedule schedule, LocalDate day, LocalTime time) {
    ZonedDateTime lastEnd = lastLessonEndToday(schedule, day);
    return lastEnd != null
        && ZonedDateTime.of(day, time, Constants.UNIVERSITY_ZONE).isBefore(lastEnd);
  }

  /** @return найперший день із занять розкладу або {@code null} */
  static LocalDate firstLessonDay(Schedule schedule) {
    if (schedule == null || schedule.sched == null) {
      return null;
    }

    LocalDate first = null;
    for (Lesson lesson : schedule.sched) {
      if (lesson == null || lesson.startsAt == null) {
        continue;
      }
      LocalDate day = lesson.startsAt.toLocalDate();
      if (first == null || day.isBefore(first)) {
        first = day;
      }
    }
    return first;
  }

  /**
   * @return момент, коли всі пари на сьогодні вже закінчилися
   *         (або 16:00, якщо пар немає)
   */
  public static long afterLessonsMillis(Schedule schedule) {
    return afterLessonsMillis(schedule, ZonedDateTime.now(Constants.UNIVERSITY_ZONE));
  }

  /** Тестовий варіант {@link #afterLessonsMillis(Schedule)} із явним «зараз». */
  static long afterLessonsMillis(Schedule schedule, ZonedDateTime now) {
    ZonedDateTime universityNow = now.withZoneSameInstant(Constants.UNIVERSITY_ZONE);
    ZonedDateTime lastEnd = lastLessonEndToday(schedule, universityNow.toLocalDate());

    ZonedDateTime at = lastEnd != null
        ? lastEnd.plusMinutes(AFTER_LESSONS_DELAY_MINUTES)
        : universityNow.toLocalDate().atTime(NO_LESSONS_HOUR, 0)
            .atZone(Constants.UNIVERSITY_ZONE);
    return at.toInstant().toEpochMilli();
  }

  /** @return час закінчення останньої пари на вказаний день або {@code null} */
  static ZonedDateTime lastLessonEndToday(Schedule schedule, LocalDate day) {
    if (schedule == null || schedule.sched == null) {
      return null;
    }

    ZonedDateTime last = null;
    for (Lesson lesson : schedule.sched) {
      if (lesson == null || lesson.endsAt == null) {
        continue;
      }
      if (!day.equals(lesson.endsAt.toLocalDate())) {
        continue;
      }
      if (last == null || lesson.endsAt.isAfter(last)) {
        last = lesson.endsAt;
      }
    }
    return last;
  }

  /**
   * Чи можна використати збережений розклад, якщо свіжий завантажити
   * не вдалося.
   *
   * <p>Підходить розклад, у якому всі заняття припадають на потрібний
   * день, або порожній розклад, оновлений саме цього дня (учорашня
   * порожня відповідь могла означати, що розклад ще не опублікували).</p>
   */
  static boolean usableAsFallback(Schedule schedule, LocalDate day) {
    if (isEmpty(schedule)) {
      // Порожній розклад довіряємо, лише якщо його завантажили сьогодні.
      return schedule != null
          && schedule.updateTime != null
          && schedule.updateTime.withZoneSameInstant(Constants.UNIVERSITY_ZONE)
              .toLocalDate().equals(day);
    }

    boolean hasLessons = false;
    for (Lesson lesson : schedule.sched) {
      if (lesson == null || lesson.startsAt == null) {
        continue;
      }
      hasLessons = true;
      if (!day.equals(lesson.startsAt.toLocalDate())) {
        return false;
      }
    }
    return hasLessons;
  }

  /** @return {@code true}, якщо розкладу немає або він не містить занять */
  static boolean isEmpty(Schedule schedule) {
    return schedule == null || schedule.sched == null || schedule.sched.isEmpty();
  }
}
