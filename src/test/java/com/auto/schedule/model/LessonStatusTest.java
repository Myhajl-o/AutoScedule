package com.auto.schedule.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class LessonStatusTest {

  private static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");
  private static final LocalDate DAY = LocalDate.of(2026, 12, 7);

  @Test
  public void lessonIsUpcomingBeforeStart() {
    assertEquals(LessonStatus.UPCOMING,
        LessonStatus.of(at(9, 0), at(10, 20), at(8, 59)));
  }

  @Test
  public void lessonIsOngoingAtStartAndInside() {
    assertEquals(LessonStatus.ONGOING,
        LessonStatus.of(at(9, 0), at(10, 20), at(9, 0)));
    assertEquals(LessonStatus.ONGOING,
        LessonStatus.of(at(9, 0), at(10, 20), at(9, 30)));
  }

  @Test
  public void lessonIsPastAtEndAndAfter() {
    assertEquals(LessonStatus.PAST,
        LessonStatus.of(at(9, 0), at(10, 20), at(10, 20)));
    assertEquals(LessonStatus.PAST,
        LessonStatus.of(at(9, 0), at(10, 20), at(11, 0)));
  }

  @Test
  public void lessonWithoutEndIsPastAfterStart() {
    assertEquals(LessonStatus.UPCOMING,
        LessonStatus.of(at(9, 0), null, at(8, 59)));
    assertEquals(LessonStatus.PAST,
        LessonStatus.of(at(9, 0), null, at(9, 1)));
  }

  @Test
  public void missingStartOrNowGivesNoStatus() {
    assertNull(LessonStatus.of(null, at(10, 20), at(9, 0)));
    assertNull(LessonStatus.of(at(9, 0), at(10, 20), null));
  }

  private static ZonedDateTime at(int hour, int minute) {
    return DAY.atTime(hour, minute).atZone(ZONE);
  }
}
