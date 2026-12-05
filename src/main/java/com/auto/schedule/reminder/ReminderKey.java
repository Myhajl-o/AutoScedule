package com.auto.schedule.reminder;

import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Message;

/**
 * Стабільні ідентифікатори нагадування про конкретну пару.
 *
 * <p>Раніше код запиту й id повідомлення залежали від тексту («In 10 min»,
 * «In 7 min»), тому повторне планування тієї самої пари створювало новий
 * будильник і друге повідомлення. Тепер ідентичність визначається лише
 * парою: днем, номером пари та предметом.</p>
 */
public final class ReminderKey {

  private static final int REQUEST_CODE_BASE = 1000000;
  private static final int REQUEST_CODE_RANGE = 1000000000;

  private static final int NOTIFICATION_ID_BASE = 1000;
  private static final int NOTIFICATION_ID_RANGE = 100000;

  private ReminderKey() {
    // утилітарний клас: лише статичні методи
  }

  /**
   * Ключ пари. {@link Lesson#id} уже містить дату, номер пари й індекс у
   * клітинці, тому він стабільний між оновленнями розкладу.
   *
   * @param lesson пара; може бути {@code null}
   * @return стабільний ключ або {@code null}
   */
  public static String of(Lesson lesson) {
    if (lesson == null) {
      return null;
    }
    if (lesson.id != null && !lesson.id.trim().isEmpty()) {
      return lesson.id.trim();
    }

    String subject = lesson.subject == null ? "" : lesson.subject.trim();
    if (lesson.startsAt == null) {
      return subject;
    }
    return subject + "|" + lesson.startsAt.toInstant().toEpochMilli();
  }

  /**
   * Ключ нагадування: явний ключ, а для старих повідомлень — текст і час.
   *
   * @param message нагадування; може бути {@code null}
   * @return стабільний ключ або {@code null}
   */
  public static String of(Message message) {
    if (message == null) {
      return null;
    }
    if (message.key != null && !message.key.trim().isEmpty()) {
      return message.key.trim();
    }
    String text = message.msg == null ? "" : message.msg;
    return text + "|" + message.time;
  }

  /** Код запиту AlarmManager для нагадування. */
  static int requestCode(String key) {
    return REQUEST_CODE_BASE + positiveHash(key) % REQUEST_CODE_RANGE;
  }

  /** Id повідомлення: повторне нагадування замінює попереднє. */
  static int notificationId(String key) {
    return NOTIFICATION_ID_BASE + positiveHash(key) % NOTIFICATION_ID_RANGE;
  }

  private static int positiveHash(String key) {
    return (key == null ? 0 : key.hashCode()) & 0x7fffffff;
  }
}
