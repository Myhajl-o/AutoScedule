package com.auto.schedule.model;

import java.time.ZonedDateTime;

/**
 * Стан пари відносно поточного моменту.
 *
 * <p>Використовується лише для відображення: у розкладі час минулої пари
 * стає сірим, поточної — жовтим, майбутньої — зеленим.</p>
 */
public enum LessonStatus {

  /** Пара вже завершилася. */
  PAST,

  /** Пара вже почалася, але ще не завершилася. */
  ONGOING,

  /** Пара ще не почалася. */
  UPCOMING;

  /**
   * Визначає стан пари.
   *
   * <p>Якщо час завершення невідомий, пара після початку вважається
   * минулою — стан «триває» без кінця визначити неможливо.</p>
   *
   * @param startsAt час початку; {@code null} — стан невідомий
   * @param endsAt   час завершення; може бути {@code null}
   * @param now      поточний момент; {@code null} — стан невідомий
   * @return стан пари або {@code null}, якщо часу недостатньо
   */
  public static LessonStatus of(ZonedDateTime startsAt, ZonedDateTime endsAt,
      ZonedDateTime now) {
    if (startsAt == null || now == null) {
      return null;
    }
    if (now.isBefore(startsAt)) {
      return UPCOMING;
    }
    if (endsAt == null || !now.isBefore(endsAt)) {
      return PAST;
    }
    return ONGOING;
  }
}
