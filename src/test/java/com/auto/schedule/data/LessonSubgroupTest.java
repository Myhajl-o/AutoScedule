package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class LessonSubgroupTest {

  private static String scheduleFixture;

  @BeforeClass
  public static void loadFixture() throws Exception {
    scheduleFixture = readResource("/fixtures/schedule.xml");
  }

  @Test
  public void parsesStoredSubgroupValues() {
    assertEquals(LessonSubgroup.ALL, LessonSubgroup.parse(null));
    assertEquals(LessonSubgroup.ALL, LessonSubgroup.parse(""));
    assertEquals(LessonSubgroup.FIRST, LessonSubgroup.parse("1"));
    assertEquals(LessonSubgroup.SECOND, LessonSubgroup.parse(" 2 "));
    assertEquals(LessonSubgroup.ALL, LessonSubgroup.parse("3"));
    assertEquals(LessonSubgroup.ALL, LessonSubgroup.normalize(0));
    assertEquals(LessonSubgroup.FIRST, LessonSubgroup.normalize(1));
    assertEquals(LessonSubgroup.SECOND, LessonSubgroup.normalize(2));
    assertEquals(LessonSubgroup.ALL, LessonSubgroup.normalize(5));
  }

  @Test
  public void extractsSubgroupMarkers() {
    assertEquals(set(1), LessonSubgroup.markers("(підгр. 1)"));
    assertEquals(set(2), LessonSubgroup.markers("(Підгр.2)"));
    assertEquals(set(1, 2),
        LessonSubgroup.markers("(підгр. 1), (підгр. 2)"));
    assertTrue(LessonSubgroup.markers("Потік АТ-25-1, АТ-25-2").isEmpty());
    assertTrue(LessonSubgroup.markers(null).isEmpty());
  }

  @Test
  public void matchesSelectedSubgroupAndKeepsCommonLessons() {
    Lesson first = new Lesson("1", "Лабораторна", null, null, "(підгр. 1)", null);
    Lesson second = new Lesson("2", "Лабораторна", null, null, "(підгр. 2)", null);
    Lesson common = new Lesson("3", "Лекція", null, null, "Потік АТ-25-1, АТ-25-2", null);
    Lesson noGroup = new Lesson("4", "Практика", null, null, null, null);

    assertTrue(LessonSubgroup.matches(first, LessonSubgroup.FIRST));
    assertFalse(LessonSubgroup.matches(first, LessonSubgroup.SECOND));
    assertTrue(LessonSubgroup.matches(second, LessonSubgroup.SECOND));
    assertFalse(LessonSubgroup.matches(second, LessonSubgroup.FIRST));
    assertTrue(LessonSubgroup.matches(common, LessonSubgroup.FIRST));
    assertTrue(LessonSubgroup.matches(common, LessonSubgroup.SECOND));
    assertTrue(LessonSubgroup.matches(noGroup, LessonSubgroup.FIRST));
    assertTrue(LessonSubgroup.matches(first, LessonSubgroup.ALL));
  }

  @Test
  public void filtersFixtureToSelectedSubgroup() {
    List<Schedule> all = new CreateSchedule().creating(scheduleFixture);
    assertEquals(27, countLessons(all));

    List<Schedule> first = LessonSubgroup.filterBySubgroup(all, LessonSubgroup.FIRST);
    assertEquals(20, countLessons(first));
    assertOnlySubgroupOrCommon(first, LessonSubgroup.FIRST);
    assertEquals(all.size(), first.size());
    assertEquals(all.get(0).updateTime, first.get(0).updateTime);

    List<Schedule> second = LessonSubgroup.filterBySubgroup(all, LessonSubgroup.SECOND);
    assertEquals(20, countLessons(second));
    assertOnlySubgroupOrCommon(second, LessonSubgroup.SECOND);

    List<Schedule> unfiltered = LessonSubgroup.filterBySubgroup(all, LessonSubgroup.ALL);
    assertEquals(27, countLessons(unfiltered));
  }

  private static void assertOnlySubgroupOrCommon(List<Schedule> days, int subgroup) {
    for (Schedule day : days) {
      for (Lesson lesson : day.sched) {
        Set<Integer> markers = new HashSet<>(LessonSubgroup.markers(lesson.group));
        markers.addAll(LessonSubgroup.markers(lesson.subject));
        assertTrue(markers.isEmpty() || markers.contains(subgroup));
      }
    }
  }

  private static Set<Integer> set(Integer... values) {
    return new HashSet<>(Arrays.asList(values));
  }

  private static int countLessons(List<Schedule> days) {
    int total = 0;
    for (Schedule day : days) {
      total += day.sched.size();
    }
    return total;
  }

  private static String readResource(String path) throws IOException {
    InputStream in = LessonSubgroupTest.class.getResourceAsStream(path);
    if (in == null) {
      throw new IOException("Не знайдено тестовий ресурс " + path);
    }
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int read;
      while ((read = in.read(buffer)) != -1) {
        out.write(buffer, 0, read);
      }
      return new String(out.toByteArray(), StandardCharsets.UTF_8);
    } finally {
      in.close();
    }
  }
}
