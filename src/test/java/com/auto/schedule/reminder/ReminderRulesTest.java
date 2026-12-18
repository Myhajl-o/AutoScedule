package com.auto.schedule.reminder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.TimeZone;

public class ReminderRulesTest {

  private static final ZoneId ZONE = Constants.UNIVERSITY_ZONE;
  private static final LocalDate DAY = LocalDate.of(2026, 11, 27);
  private static final LocalDate NEXT_DAY = DAY.plusDays(1);

  @Test
  public void targetDayIsTodayBeforeLastLesson() {
    Schedule schedule = schedule(lesson(DAY, 9, 0, 10, 30));

    assertEquals(DAY, ReminderRules.targetDay(schedule, DAY, LocalTime.of(8, 0)));
  }

  @Test
  public void targetDayIsTomorrowAfterLastLesson() {
    Schedule schedule = schedule(lesson(DAY, 9, 0, 10, 30));

    assertEquals(NEXT_DAY, ReminderRules.targetDay(schedule, DAY, LocalTime.of(11, 0)));
  }

  @Test
  public void targetDayWithoutLessonsIsTodayBefore16() {
    Schedule empty = new Schedule(at(DAY, 12, 0), Collections.<Lesson>emptyList());

    assertEquals(DAY, ReminderRules.targetDay(empty, DAY, LocalTime.of(15, 59)));
  }

  @Test
  public void targetDayWithoutLessonsIsTomorrowAt16() {
    Schedule empty = new Schedule(at(DAY, 12, 0), Collections.<Lesson>emptyList());

    assertEquals(NEXT_DAY, ReminderRules.targetDay(empty, DAY, LocalTime.of(16, 0)));
  }

  @Test
  public void targetDayKeepsStoredFutureDay() {
    Schedule schedule = schedule(lesson(NEXT_DAY, 9, 0, 10, 30));

    assertEquals(NEXT_DAY, ReminderRules.targetDay(schedule, DAY, LocalTime.of(8, 0)));
  }

  @Test
  public void afterLessonsIsFiveMinutesAfterLastLesson() {
    Schedule schedule = schedule(lesson(DAY, 9, 0, 10, 30));
    ZonedDateTime now = at(DAY, 9, 0);

    long expected = at(DAY, 10, 35).toInstant().toEpochMilli();
    assertEquals(expected, ReminderRules.afterLessonsMillis(schedule, now));
  }

  @Test
  public void afterLessonsWithoutLessonsIs16() {
    Schedule empty = new Schedule(at(DAY, 9, 0), Collections.<Lesson>emptyList());
    ZonedDateTime now = at(DAY, 9, 0);

    long expected = at(DAY, 16, 0).toInstant().toEpochMilli();
    assertEquals(expected, ReminderRules.afterLessonsMillis(empty, now));
  }

  @Test
  public void fallbackAcceptsScheduleForSameDay() {
    Schedule schedule = schedule(lesson(DAY, 9, 0, 10, 30));

    assertTrue(ReminderRules.usableAsFallback(schedule, DAY));
  }

  @Test
  public void fallbackRejectsScheduleForAnotherDay() {
    Schedule schedule = schedule(lesson(NEXT_DAY, 9, 0, 10, 30));

    assertFalse(ReminderRules.usableAsFallback(schedule, DAY));
  }

  @Test
  public void fallbackAcceptsEmptyScheduleUpdatedOnRequestedDay() {
    Schedule todayMorning =
        new Schedule(at(DAY, 7, 30), Collections.<Lesson>emptyList());

    assertTrue(ReminderRules.usableAsFallback(todayMorning, DAY));
  }

  @Test
  public void fallbackRejectsEmptyScheduleUpdatedYesterday() {
    // Учорашня порожня відповідь могла означати, що розклад ще не опублікували.
    Schedule yesterdayEvening =
        new Schedule(at(DAY.minusDays(1), 18, 0), Collections.<Lesson>emptyList());

    assertFalse(ReminderRules.usableAsFallback(yesterdayEvening, DAY));
  }

  @Test
  public void fallbackRejectsOldEmptySchedule() {
    Schedule old =
        new Schedule(at(DAY.minusDays(2), 18, 0), Collections.<Lesson>emptyList());

    assertFalse(ReminderRules.usableAsFallback(old, DAY));
  }

  @Test
  public void fallbackRejectsNull() {
    assertFalse(ReminderRules.usableAsFallback(null, DAY));
  }

  @Test
  public void refreshKeepsTodayWhenFreshScheduleHasUnfinishedLesson() {
    Schedule known = schedule(lesson(DAY, 8, 0, 10, 50));
    Schedule freshToday = schedule(lesson(DAY, 14, 20, 15, 40));

    assertEquals(DAY, ReminderRules.targetDayAfterRefresh(
        known, freshToday, DAY, LocalTime.of(12, 0)));
  }

  @Test
  public void refreshMovesToTomorrowWhenFreshDayIsOver() {
    Schedule known = schedule(lesson(DAY, 8, 0, 10, 50));
    Schedule freshToday = schedule(lesson(DAY, 8, 0, 10, 50));

    assertEquals(NEXT_DAY, ReminderRules.targetDayAfterRefresh(
        known, freshToday, DAY, LocalTime.of(12, 0)));
  }

  @Test
  public void refreshKeepsStoredFutureDayWhenTodayHasNoLessons() {
    Schedule known = schedule(lesson(NEXT_DAY, 9, 0, 10, 30));
    Schedule freshToday = new Schedule(at(DAY, 12, 0), Collections.<Lesson>emptyList());

    assertEquals(NEXT_DAY, ReminderRules.targetDayAfterRefresh(
        known, freshToday, DAY, LocalTime.of(12, 0)));
  }

  @Test
  public void rulesUseUniversityZoneRegardlessOfDeviceZone() {
    TimeZone original = TimeZone.getDefault();
    try {
      TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
      Schedule schedule = schedule(lesson(DAY, 9, 0, 10, 30));

      assertEquals(DAY, ReminderRules.targetDay(schedule, DAY, LocalTime.of(10, 0)));
      assertEquals(NEXT_DAY, ReminderRules.targetDay(schedule, DAY, LocalTime.of(10, 31)));
      assertTrue(ReminderRules.hasUnfinishedLessons(schedule, DAY, LocalTime.of(10, 0)));
      assertFalse(ReminderRules.hasUnfinishedLessons(schedule, DAY, LocalTime.of(10, 31)));
    } finally {
      TimeZone.setDefault(original);
    }
  }

  @Test
  public void fallbackComparesUpdateTimeInUniversityZone() {
    TimeZone original = TimeZone.getDefault();
    try {
      TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
      // 27.11 23:30 UTC — це вже 28.11 01:30 за київським часом.
      ZonedDateTime updateTime = ZonedDateTime.of(
          DAY, LocalTime.of(23, 30), ZoneId.of("UTC"));
      Schedule empty = new Schedule(updateTime, Collections.<Lesson>emptyList());

      assertTrue(ReminderRules.usableAsFallback(empty, NEXT_DAY));
      assertFalse(ReminderRules.usableAsFallback(empty, DAY));
    } finally {
      TimeZone.setDefault(original);
    }
  }

  private static Schedule schedule(Lesson... lessons) {
    return new Schedule(at(DAY, 6, 0),
        new ArrayList<Lesson>(Arrays.asList(lessons)));
  }

  private static Lesson lesson(LocalDate day, int startHour, int startMinute,
      int endHour, int endMinute) {
    return new Lesson(day + "#1", "Lesson",
        at(day, startHour, startMinute), at(day, endHour, endMinute), null, null);
  }

  private static ZonedDateTime at(LocalDate day, int hour, int minute) {
    return ZonedDateTime.of(day, LocalTime.of(hour, minute), ZONE);
  }
}
