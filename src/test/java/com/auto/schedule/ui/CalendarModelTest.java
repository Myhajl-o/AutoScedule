package com.auto.schedule.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class CalendarModelTest {

  private static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");

  @Test
  public void lessonDaysComeFromLessonsNotFromEmptySchedules() {
    List<Schedule> scheduleDays = Arrays.asList(
        schedule(lesson(LocalDate.of(2026, 12, 5)), lesson(LocalDate.of(2026, 12, 5))),
        schedule(),
        null);

    Set<LocalDate> days = CalendarModel.lessonDays(scheduleDays);

    assertEquals(Collections.singleton(LocalDate.of(2026, 12, 5)), days);
  }

  @Test
  public void firstMonthFromLessonDaySetUsesEarliestDay() {
    Set<LocalDate> days = new java.util.HashSet<>(Arrays.asList(
        null,
        LocalDate.of(2027, 1, 4),
        LocalDate.of(2026, 12, 28),
        LocalDate.of(2026, 12, 1)));

    assertEquals(YearMonth.of(2026, 12),
        CalendarModel.firstMonth(days, LocalDate.of(2027, 3, 1)));
  }

  @Test
  public void firstMonthFromEmptyLessonDaySetFallsBack() {
    LocalDate fallback = LocalDate.of(2027, 3, 1);

    assertEquals(YearMonth.of(2027, 3),
        CalendarModel.firstMonth(Collections.<LocalDate>emptySet(), fallback));
    assertEquals(YearMonth.of(2027, 3),
        CalendarModel.firstMonth((Set<LocalDate>) null, fallback));
  }

  @Test
  public void monthsWithLessonsAreSortedAndUnique() {
    Set<LocalDate> days = new java.util.HashSet<>(Arrays.asList(
        LocalDate.of(2027, 1, 4),
        LocalDate.of(2026, 12, 28),
        LocalDate.of(2026, 12, 1)));

    assertEquals(Arrays.asList(YearMonth.of(2026, 12), YearMonth.of(2027, 1)),
        CalendarModel.monthsWithLessons(days));
    assertTrue(CalendarModel.monthsWithLessons(Collections.<LocalDate>emptySet()).isEmpty());
    assertTrue(CalendarModel.monthsWithLessons(null).isEmpty());
  }

  @Test
  public void academicMonthsCoverSeptemberThroughJune() {
    List<YearMonth> months = CalendarModel.academicMonths(LocalDate.of(2026, 12, 17));

    assertEquals(10, months.size());
    assertEquals(YearMonth.of(2026, 9), months.get(0));
    assertEquals(YearMonth.of(2027, 6), months.get(9));

    List<YearMonth> spring = CalendarModel.academicMonths(LocalDate.of(2027, 2, 1));
    assertEquals(YearMonth.of(2026, 9), spring.get(0));
    assertEquals(YearMonth.of(2027, 6), spring.get(9));

    List<YearMonth> summer = CalendarModel.academicMonths(LocalDate.of(2027, 8, 1));
    assertEquals(YearMonth.of(2027, 9), summer.get(0));
    assertEquals(YearMonth.of(2028, 6), summer.get(9));
  }

  @Test
  public void pickerDisablesOnlyDatesBeforeConfirmedStart() {
    LocalDate start = LocalDate.of(2026, 12, 10);

    assertTrue(CalendarModel.isPickerDateClickable(
        LocalDate.of(2026, 12, 1), null, false));
    assertTrue(CalendarModel.isPickerDateClickable(start, start, true));
    assertTrue(CalendarModel.isPickerDateClickable(
        LocalDate.of(2026, 12, 11), start, true));
    assertFalse(CalendarModel.isPickerDateClickable(
        LocalDate.of(2026, 12, 9), start, true));
    assertFalse(CalendarModel.isPickerDateClickable(null, start, true));
  }

  @Test
  public void monthStartsWithMondayAndHasFullWeeks() {
    YearMonth september = YearMonth.of(2026, 9);
    List<CalendarModel.Cell> cells = CalendarModel.month(
        september, Collections.<LocalDate>emptySet(), LocalDate.of(2026, 9, 1));

    assertEquals(0, cells.size() % 7);
    assertNull(cells.get(0).date); // 1 вересня 2026 — вівторок
    assertEquals(LocalDate.of(2026, 9, 1), cells.get(1).date);
    assertEquals(30, cells.get(30).date.getDayOfMonth());
  }

  @Test
  public void cellsMarkLessonsAndToday() {
    LocalDate today = LocalDate.of(2026, 9, 15);
    LocalDate withLesson = LocalDate.of(2026, 9, 16);

    List<CalendarModel.Cell> cells = CalendarModel.month(
        YearMonth.of(2026, 9),
        Collections.singleton(withLesson),
        today);

    CalendarModel.Cell todayCell = cells.get(15);
    CalendarModel.Cell lessonCell = cells.get(16);

    assertTrue(todayCell.today);
    assertFalse(todayCell.hasLessons);
    assertFalse(lessonCell.today);
    assertTrue(lessonCell.hasLessons);
  }

  private static Schedule schedule(Lesson... lessons) {
    return new Schedule(ZonedDateTime.now(),
        new ArrayList<>(Arrays.asList(lessons)));
  }

  private static Lesson lesson(LocalDate date) {
    return new Lesson(date + "#1", "Math",
        ZonedDateTime.of(date, LocalTime.of(9, 0), ZONE),
        ZonedDateTime.of(date, LocalTime.of(10, 20), ZONE),
        null, null);
  }
}
