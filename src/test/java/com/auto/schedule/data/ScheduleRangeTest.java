package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.time.LocalDate;

public class ScheduleRangeTest {

  @Test
  public void currentRangeCoversSevenDaysFromToday() {
    LocalDate today = LocalDate.of(2026, 11, 11);

    ScheduleRange range = ScheduleRange.current(today);

    assertEquals(today, range.start);
    assertEquals(LocalDate.of(2026, 11, 17), range.end);
    assertEquals(7, range.days());
  }

  @Test
  public void formatsDatesAsServerExpects() {
    ScheduleRange range = ScheduleRange.of(
        LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 20));

    assertEquals("11.11.2026", range.startText());
    assertEquals("20.11.2026", range.endText());
    assertEquals("11.11.2026-20.11.2026", range.displayText());
    assertEquals("11.11.2026 - 20.11.2026", range.toString());
  }

  @Test
  public void displayTextShowsSingleDateForOneDay() {
    ScheduleRange range = ScheduleRange.forDay(LocalDate.of(2026, 12, 17));

    assertEquals("17.12.2026", range.displayText());
  }

  @Test
  public void formatsLeadingZeros() {
    ScheduleRange range = ScheduleRange.current(LocalDate.of(2027, 1, 5));

    assertEquals("05.01.2027", range.startText());
    assertEquals("11.01.2027", range.endText());
  }

  @Test
  public void rejectsMissingOrReversedBounds() {
    try {
      ScheduleRange.of(null, LocalDate.of(2026, 11, 20));
      fail("null start should be rejected");
    } catch (IllegalArgumentException expected) {
      // очікувано
    }

    try {
      ScheduleRange.of(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 11));
      fail("reversed range should be rejected");
    } catch (IllegalArgumentException expected) {
      // очікувано
    }
  }

  @Test
  public void forDayCoversSingleInclusiveDay() {
    LocalDate day = LocalDate.of(2026, 11, 11);

    ScheduleRange range = ScheduleRange.forDay(day);

    assertEquals(day, range.start);
    assertEquals(day, range.end);
    assertEquals(1, range.days());
    assertTrue(range.contains(day));
  }

  @Test
  public void coveringExpandsRangeToIncludeDay() {
    ScheduleRange base = ScheduleRange.of(
        LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 17));

    assertEquals(base, ScheduleRange.covering(base, LocalDate.of(2026, 11, 15)));

    ScheduleRange later = ScheduleRange.covering(base, LocalDate.of(2026, 11, 25));
    assertEquals(LocalDate.of(2026, 11, 11), later.start);
    assertEquals(LocalDate.of(2026, 11, 25), later.end);

    ScheduleRange earlier = ScheduleRange.covering(base, LocalDate.of(2026, 11, 1));
    assertEquals(LocalDate.of(2026, 11, 1), earlier.start);
    assertEquals(LocalDate.of(2026, 11, 17), earlier.end);

    assertEquals(ScheduleRange.forDay(LocalDate.of(2026, 11, 15)),
        ScheduleRange.covering(null, LocalDate.of(2026, 11, 15)));
  }

  @Test
  public void containsUsesInclusiveBounds() {
    ScheduleRange range = ScheduleRange.of(
        LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 20));

    assertTrue(range.contains(LocalDate.of(2026, 11, 11)));
    assertTrue(range.contains(LocalDate.of(2026, 11, 20)));
    assertFalse(range.contains(LocalDate.of(2026, 11, 10)));
    assertFalse(range.contains(LocalDate.of(2026, 11, 21)));
    assertFalse(range.contains(null));
  }
}
