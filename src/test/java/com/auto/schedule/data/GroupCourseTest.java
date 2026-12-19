package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public class GroupCourseTest {

  private static final LocalDate DECEMBER_2026 = LocalDate.of(2026, 12, 19);

  @Test
  public void bachelorGroupsMapToCoursesOneThroughFour() {
    assertEquals(1, GroupCourse.courseOf("ІП-26-1", DECEMBER_2026));
    assertEquals(2, GroupCourse.courseOf("ІП-25-2", DECEMBER_2026));
    assertEquals(3, GroupCourse.courseOf("ІП-24-1К", DECEMBER_2026));
    assertEquals(4, GroupCourse.courseOf("ІП-23-1", DECEMBER_2026));
  }

  @Test
  public void masterGroupsMapToCoursesFiveAndSix() {
    assertEquals(5, GroupCourse.courseOf("ІПм-26-1", DECEMBER_2026));
    assertEquals(6, GroupCourse.courseOf("ІПм-25-1", DECEMBER_2026));
    assertEquals(6, GroupCourse.courseOf("ПУАмз-25-1", DECEMBER_2026));
  }

  @Test
  public void uppercaseLetterInSpecialtyIsNotMasterMarker() {
    assertEquals(4, GroupCourse.courseOf("АМ-23-1", DECEMBER_2026));
    assertEquals(1, GroupCourse.courseOf("ПЗМ-26-1", DECEMBER_2026));
  }

  @Test
  public void namesWithYearAtEndAreParsed() {
    assertEquals(2, GroupCourse.courseOf("А-C1-25", DECEMBER_2026));
    assertEquals(3, GroupCourse.courseOf("А051-24", DECEMBER_2026));
    assertEquals(3, GroupCourse.courseOf("Д-24", DECEMBER_2026));
    assertEquals(0, GroupCourse.courseOf("Без року", DECEMBER_2026));
  }

  @Test
  public void academicYearChangesInSeptember() {
    assertEquals(1, GroupCourse.courseOf("ІП-25-1", LocalDate.of(2026, 8, 31)));
    assertEquals(2, GroupCourse.courseOf("ІП-25-1", LocalDate.of(2026, 9, 1)));
    assertEquals(1, GroupCourse.courseOf("ІП-26-1", LocalDate.of(2027, 1, 10)));
  }

  @Test
  public void filterByCourseKeepsOnlySelectedCourse() {
    List<String> groups = Arrays.asList(
        "ІП-26-1", "ІП-25-1", "ІП-24-1", "ІП-23-1", "ІПм-26-1", "ІПм-25-1");

    assertEquals(Arrays.asList("ІП-26-1"),
        GroupCourse.filterByCourse(groups, 1, DECEMBER_2026));
    assertEquals(Arrays.asList("ІПм-26-1"),
        GroupCourse.filterByCourse(groups, 5, DECEMBER_2026));
    assertEquals(groups, GroupCourse.filterByCourse(groups, 0, DECEMBER_2026));
    assertTrue(GroupCourse.filterByCourse(groups, 9, DECEMBER_2026).contains("ІП-23-1"));
    assertFalse(GroupCourse.filterByCourse(groups, 1, DECEMBER_2026).contains("ІП-25-1"));
  }
}
