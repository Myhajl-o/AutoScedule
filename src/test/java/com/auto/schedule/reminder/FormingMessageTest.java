package com.auto.schedule.reminder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Message;
import com.auto.schedule.model.Schedule;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;

public class FormingMessageTest {

  private static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");
  private static final LocalDate DAY = LocalDate.of(2026, 11, 27);
  private static final LocalDate NEXT_DAY = DAY.plusDays(1);

  private final FormingMessage forming = new FormingMessage();

  @Test
  public void schedulesReminderTenMinutesBeforeLesson() {
    ZonedDateTime now = at(DAY, 8, 0);
    Schedule schedule = schedule(lesson(DAY, 9, 0, 10, 20, "Math"));

    java.util.List<Message> messages = forming.forming(schedule, DAY, now);

    assertEquals(1, messages.size());
    assertEquals(at(DAY, 8, 50), messages.get(0).time);
    assertTrue(messages.get(0).msg.contains("Через 10 хв"));
    assertTrue(messages.get(0).msg.contains("09:00"));
  }

  @Test
  public void schedulesForRequestedDayNotOnlyToday() {
    ZonedDateTime now = at(DAY, 20, 0);
    Schedule schedule = schedule(lesson(NEXT_DAY, 9, 0, 10, 20, "Physics"));

    java.util.List<Message> messages = forming.forming(schedule, NEXT_DAY, now);

    assertEquals(1, messages.size());
    assertEquals(at(NEXT_DAY, 8, 50), messages.get(0).time);
    assertTrue(messages.get(0).msg.contains("09:00"));
  }

  @Test
  public void ignoresLessonsOnOtherDays() {
    ZonedDateTime now = at(DAY, 7, 0);
    Schedule schedule = schedule(
        lesson(DAY, 9, 0, 10, 20, "Math"),
        lesson(NEXT_DAY, 9, 0, 10, 20, "Physics"));

    java.util.List<Message> messages = forming.forming(schedule, DAY, now);

    assertEquals(1, messages.size());
    assertTrue(messages.get(0).msg.contains("Math"));
  }

  @Test
  public void skipsLessonsThatAlreadyStarted() {
    ZonedDateTime now = at(DAY, 10, 0);
    Schedule schedule = schedule(lesson(DAY, 9, 0, 10, 20, "Math"));

    assertTrue(forming.forming(schedule, DAY, now).isEmpty());
  }

  @Test
  public void remindsImmediatelyWhenLessThanTenMinutesLeft() {
    ZonedDateTime now = at(DAY, 8, 0);
    Schedule schedule = schedule(lesson(DAY, 8, 5, 9, 20, "Math"));

    java.util.List<Message> messages = forming.forming(schedule, DAY, now);

    assertEquals(1, messages.size());
    assertEquals(now, messages.get(0).time);
    assertTrue(messages.get(0).msg.contains("Через 5 хв"));
  }

  @Test
  public void sameLessonKeepsOneStableKeyAcrossSchedulingPasses() {
    Lesson lesson = lesson(DAY, 8, 5, 9, 20, "Math");

    Message early = forming.forming(schedule(lesson), DAY, at(DAY, 7, 0)).get(0);
    Message late = forming.forming(schedule(lesson), DAY, at(DAY, 8, 0)).get(0);

    // Текст і час нагадування різні, але пара та сама — ключ не змінюється.
    assertNotEquals(early.msg, late.msg);
    assertEquals(early.key, late.key);
    assertEquals(ReminderKey.requestCode(early.key),
        ReminderKey.requestCode(late.key));
  }

  @Test
  public void sortsMessagesByTime() {
    ZonedDateTime now = at(DAY, 7, 0);
    Schedule schedule = schedule(
        lesson(DAY, 10, 0, 11, 20, "Second"),
        lesson(DAY, 9, 0, 10, 20, "First"));

    java.util.List<Message> messages = forming.forming(schedule, DAY, now);

    assertEquals(2, messages.size());
    assertEquals(at(DAY, 8, 50), messages.get(0).time);
    assertEquals(at(DAY, 9, 50), messages.get(1).time);
  }

  @Test
  public void formatsUkrainianGroupAndFallbackSubject() {
    Lesson lesson = new Lesson(DAY + "#1", " ", at(DAY, 9, 0),
        at(DAY, 10, 20), " ГР-1 ", null);

    java.util.List<Message> messages = forming.forming(schedule(lesson), DAY, at(DAY, 8, 0));

    assertEquals("Через 10 хв: Пара о 09:00\nГрупа: ГР-1", messages.get(0).msg);
  }

  @Test
  public void toleratesMissingData() {
    ZonedDateTime now = at(DAY, 7, 0);

    assertTrue(forming.forming(null, DAY, now).isEmpty());
    assertTrue(forming.forming(schedule(), DAY, now).isEmpty());
    assertTrue(forming.forming(schedule(), null, now).isEmpty());
  }

  private static Schedule schedule(Lesson... lessons) {
    return new Schedule(ZonedDateTime.now(),
        new ArrayList<Lesson>(Arrays.asList(lessons)));
  }

  private static Lesson lesson(LocalDate day, int startHour, int startMinute,
      int endHour, int endMinute, String subject) {
    return new Lesson(day + "#1", subject,
        at(day, startHour, startMinute), at(day, endHour, endMinute), null, null);
  }

  private static ZonedDateTime at(LocalDate day, int hour, int minute) {
    return ZonedDateTime.of(day, LocalTime.of(hour, minute), ZONE);
  }
}
