package com.auto.schedule.reminder;

import android.content.Context;

import com.auto.schedule.R;
import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Message;
import com.auto.schedule.model.Schedule;
import com.auto.schedule.settings.AppLocale;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Формує нагадування за 10 хвилин до початку кожної пари.
 *
 * <p>Бере лише заняття за вказаний день, які ще не почалися. Якщо до
 * початку пари залишилося менш ніж 10 хвилин, нагадування створюється на
 * поточний момент — щоб воно прийшло одразу, а не загубилося.</p>
 */
public class FormingMessage {

  /** За скільки хвилин до початку пари нагадувати. */
  public static final int REMIND_BEFORE_MINUTES = 10;

  /** Час, який показується в тексті нагадування. */
  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("HH:mm");

  /**
   * Створює нагадування на сьогодні.
   *
   * @param sched розклад на один день; {@code null} ігнорується
   * @return нагадування, відсортовані за часом; ніколи не {@code null}
   */
  public List<Message> forming(Schedule sched) {
    return forming(sched, LocalDate.now(Constants.UNIVERSITY_ZONE));
  }

  /**
   * Створює нагадування на вказаний день.
   *
   * @param sched розклад на один день; {@code null} ігнорується
   * @param day   день, для якого потрібні нагадування
   * @return нагадування, відсортовані за часом; ніколи не {@code null}
   */
  public List<Message> forming(Schedule sched, LocalDate day) {
    return forming(sched, day, ZonedDateTime.now(Constants.UNIVERSITY_ZONE));
  }

  /** Тестовий варіант {@link #forming(Schedule, LocalDate)} із явним «зараз». */
  List<Message> forming(Schedule sched, LocalDate day, ZonedDateTime now) {
    return formingInternal(sched, day, now, null);
  }

  /**
   * Локалізований варіант створення нагадувань для вказаного дня.
   *
   * <p>Текст береться з ресурсів вибраної в налаштуваннях мови; назва
   * пари не перекладається.</p>
   */
  public List<Message> forming(Context context, Schedule sched, LocalDate day) {
    Context localized = context == null ? null : AppLocale.localize(context);
    return formingInternal(sched, day,
        ZonedDateTime.now(Constants.UNIVERSITY_ZONE), localized);
  }

  /** Тестовий локалізований варіант із явним «зараз». */
  List<Message> forming(Context context, Schedule sched, LocalDate day,
      ZonedDateTime now) {
    Context localized = context == null ? null : AppLocale.localize(context);
    return formingInternal(sched, day, now, localized);
  }

  private List<Message> formingInternal(Schedule sched, LocalDate day,
      ZonedDateTime now, Context localizedContext) {
    List<Message> messages = new ArrayList<>();
    if (sched == null || sched.sched == null || day == null || now == null) {
      return messages;
    }

    for (Lesson lesson : sched.sched) {
      if (lesson == null || lesson.startsAt == null) {
        continue;
      }
      if (!day.equals(lesson.startsAt.toLocalDate())) {
        // Розклад може містити інший день, якщо він завантажений наперед.
        continue;
      }

      if (!lesson.startsAt.isAfter(now)) {
        // Пара вже почалася — нагадувати нема про що.
        continue;
      }

      ZonedDateTime remindAt = lesson.startsAt.minusMinutes(REMIND_BEFORE_MINUTES);
      boolean immediately = remindAt.isBefore(now);
      if (immediately) {
        // До початку менш ніж 10 хвилин — нагадуємо одразу.
        remindAt = now;
      }

      int minutesBefore = immediately
          ? minutesUntil(now, lesson.startsAt)
          : REMIND_BEFORE_MINUTES;
      messages.add(new Message(ReminderKey.of(lesson),
          text(lesson, minutesBefore, localizedContext), remindAt));
    }

    Collections.sort(messages, new Comparator<Message>() {
      @Override
      public int compare(Message first, Message second) {
        return first.time.compareTo(second.time);
      }
    });
    return messages;
  }

  /** @return скільки хвилин залишилося до початку, округлено вгору (мінімум 1) */
  private static int minutesUntil(ZonedDateTime now, ZonedDateTime startsAt) {
    long seconds = Duration.between(now, startsAt).getSeconds();
    return (int) Math.max(1, (seconds + 59) / 60);
  }

  /** Текст повідомлення: назва пари вже містить тип і аудиторію. */
  private String text(Lesson lesson, int minutesBefore) {
    String subject = lesson.subject == null || lesson.subject.trim().isEmpty()
        ? "Пара"
        : lesson.subject;

    StringBuilder text = new StringBuilder()
        .append("Через ").append(minutesBefore).append(" хв: ")
        .append(subject)
        .append(" о ").append(TIME_FORMAT.format(lesson.startsAt));

    // Сервер не друкує групу, якщо пара саме для групи студента.
    if (lesson.group != null && !lesson.group.trim().isEmpty()) {
      text.append('\n').append("Група: ").append(lesson.group.trim());
    }
    return text.toString();
  }

  /** Локалізований текст повідомлення з ресурсів вибраної мови. */
  private String text(Lesson lesson, int minutesBefore, Context context) {
    if (context == null) {
      return text(lesson, minutesBefore);
    }
    String subject = lesson.subject == null || lesson.subject.trim().isEmpty()
        ? context.getString(R.string.reminder_subject_fallback)
        : lesson.subject;

    StringBuilder text = new StringBuilder(context.getString(R.string.reminder_text,
        minutesBefore, subject, TIME_FORMAT.format(lesson.startsAt)));

    // Сервер не друкує групу, якщо пара саме для групи студента.
    if (lesson.group != null && !lesson.group.trim().isEmpty()) {
      text.append('\n').append(context.getString(R.string.reminder_group,
          lesson.group.trim()));
    }
    return text.toString();
  }
}
