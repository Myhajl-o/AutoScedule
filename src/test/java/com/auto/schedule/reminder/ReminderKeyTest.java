package com.auto.schedule.reminder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Message;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class ReminderKeyTest {

  private static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");
  private static final LocalDate DAY = LocalDate.of(2026, 12, 7);

  @Test
  public void keyDoesNotDependOnReminderTextOrTime() {
    Message tenMinutes = new Message("2026-12-07#1#1", "In 10 min: Math", at(8, 50));
    Message fiveMinutes = new Message("2026-12-07#1#1", "In 5 min: Math", at(8, 55));

    String key = ReminderKey.of(tenMinutes);
    assertEquals(key, ReminderKey.of(fiveMinutes));
    assertEquals(ReminderKey.requestCode(key),
        ReminderKey.requestCode(ReminderKey.of(fiveMinutes)));
    assertEquals(ReminderKey.notificationId(key),
        ReminderKey.notificationId(ReminderKey.of(fiveMinutes)));
  }

  @Test
  public void differentLessonsGetDifferentKeysAndCodes() {
    Message first = new Message("2026-12-07#1#1", "In 10 min: Math", at(8, 50));
    Message second = new Message("2026-12-07#2#1", "In 10 min: Math", at(9, 50));

    assertNotEquals(ReminderKey.of(first), ReminderKey.of(second));
    assertNotEquals(ReminderKey.requestCode(ReminderKey.of(first)),
        ReminderKey.requestCode(ReminderKey.of(second)));
  }

  @Test
  public void lessonKeyPrefersStableId() {
    Lesson lesson = new Lesson("2026-12-07#1#1", "Math",
        at(9, 0), at(10, 20), null, null);

    assertEquals("2026-12-07#1#1", ReminderKey.of(lesson));
  }

  @Test
  public void lessonWithoutIdFallsBackToSubjectAndStart() {
    Lesson lesson = new Lesson(null, " Math ",
        at(9, 0), at(10, 20), null, null);

    String key = ReminderKey.of(lesson);
    assertEquals("Math|" + at(9, 0).toInstant().toEpochMilli(), key);
  }

  @Test
  public void missingDataGivesNullKey() {
    assertNull(ReminderKey.of((Lesson) null));
    assertNull(ReminderKey.of((Message) null));
  }

  private static ZonedDateTime at(int hour, int minute) {
    return ZonedDateTime.of(DAY, LocalTime.of(hour, minute), ZONE);
  }
}
