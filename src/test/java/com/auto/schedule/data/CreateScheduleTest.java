package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.TimeZone;

public class CreateScheduleTest {

  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("dd.MM.yyyy");

  private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);
  private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 8);

  private final CreateSchedule creator = new CreateSchedule();

  @Test
  public void groupsLessonsByDayAndSortsByTime() {
    String html = day(MONDAY)
        + row(2, "09:30", "10:50", "Фізика", "Лаб", "ІП-21", "1.100.ауд.")
        + row(1, "08:00", "09:20", "Математика", "Пр", "ІП-21", "1.101.ауд.")
        + day(TUESDAY)
        + row(1, "08:00", "09:20", "Історія", "Лек", "ІП-21", "2.200.ауд.");

    List<Schedule> week = creator.creating(html);

    assertEquals(2, week.size());
    assertEquals(2, week.get(0).sched.size());
    assertTrue(week.get(0).sched.get(0).subject.startsWith("Математика"));
    assertTrue(week.get(0).sched.get(1).subject.startsWith("Фізика"));
    assertEquals(1, week.get(1).sched.size());
    assertTrue(week.get(1).sched.get(0).subject.startsWith("Історія"));
  }

  @Test
  public void parsesTeacherScheduleWithGrNameAndRemoteMarker() {
    String html = day(MONDAY)
        + "<tr><td>4</td><td>12:50<br>14:10</td>"
        + "<td class=\"rozklad-cell-text\"> "
        + "<img src=\"./home-16.ico\"><span class=\"remote_work1\">дистанційно</span><br>"
        + "<span class=\"p_name\">Алгоритми</span> "
        + "(<span class=\"p_type_name\">КЕк</span>)<br> "
        + "<span class=\"gr_name\">ІПз-25-1</span><br>"
        + " </td></tr>";

    List<Schedule> week = creator.creating(html);

    assertEquals(1, week.size());
    Lesson lesson = week.get(0).sched.get(0);
    assertEquals("ІПз-25-1", lesson.group);
    assertTrue(lesson.subject.contains("Алгоритми"));
    assertTrue(lesson.subject.contains("дистанційно"));
  }

  @Test
  public void selectsRequestedDayFromWeek() {
    String html = day(MONDAY)
        + row(1, "08:00", "09:20", "Математика", "Пр", "ІП-21", "1.101.ауд.")
        + day(TUESDAY)
        + row(1, "08:00", "09:20", "Історія", "Лек", "ІП-21", "2.200.ауд.");

    List<Schedule> week = creator.creating(html);
    Schedule tuesday = CreateSchedule.selectDay(week, TUESDAY);

    assertEquals(1, tuesday.sched.size());
    assertTrue(tuesday.sched.get(0).subject.startsWith("Історія"));
  }

  @Test
  public void missingDayGivesEmptySchedule() {
    String html = day(MONDAY)
        + row(1, "08:00", "09:20", "Математика", "Пр", "ІП-21", "1.101.ауд.");

    List<Schedule> week = creator.creating(html);
    Schedule sunday = CreateSchedule.selectDay(week, LocalDate.of(2026, 12, 13));

    assertTrue(sunday.sched.isEmpty());
  }

  @Test
  public void lessonTimesUseUniversityZoneRegardlessOfDeviceZone() {
    TimeZone original = TimeZone.getDefault();
    try {
      // Телефон у Варшаві не має зсувати час пар ІФНТУНГ.
      TimeZone.setDefault(TimeZone.getTimeZone("Europe/Warsaw"));

      String html = day(MONDAY)
          + row(1, "08:00", "09:20", "Математика", "Пр", "ІП-21", "1.101.ауд.");

      Lesson lesson = creator.creating(html).get(0).sched.get(0);

      assertEquals(Constants.UNIVERSITY_ZONE, lesson.startsAt.getZone());
      assertEquals(ZoneId.of("Europe/Kiev"), lesson.startsAt.getZone());
      assertEquals(8, lesson.startsAt.getHour());
    } finally {
      TimeZone.setDefault(original);
    }
  }

  private static String day(LocalDate date) {
    return "<h4>" + DATE.format(date) + " <small>День</small></h4>";
  }

  private static String row(int number, String start, String end,
      String subject, String type, String group, String room) {
    return "<tr><td>" + number + "</td><td>" + start + "<br>" + end + "</td>"
        + "<td class=\"rozklad-cell-text\">"
        + "<span class=\"p_name\">" + subject + "</span> "
        + "(<span class=\"p_type_name\">" + type + "</span>)<br> "
        + "<span class=\"gr2_name\">" + group + "</span><br> "
        + "<span class=\"room_name\">" + room + "</span><br>"
        + "</td></tr>";
  }
}
