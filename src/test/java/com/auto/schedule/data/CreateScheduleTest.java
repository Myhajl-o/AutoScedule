package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

public class CreateScheduleTest {

  private static String scheduleFixture;

  private final CreateSchedule creator = new CreateSchedule();

  @BeforeClass
  public static void loadFixture() throws Exception {
    scheduleFixture = readResource("/fixtures/schedule.xml");
  }

  @Test
  public void parsesXmlFixtureIntoDaysAndLessons() {
    List<Schedule> days = creator.creating(scheduleFixture);

    assertEquals(7, days.size());
    int total = 0;
    Set<String> ids = new HashSet<>();
    for (Schedule day : days) {
      total += day.sched.size();
      for (Lesson lesson : day.sched) {
        assertTrue(ids.add(lesson.id));
      }
    }
    assertEquals(27, total);
    assertEquals(27, ids.size());

    Schedule firstDay = days.get(0);
    assertEquals(4, firstDay.sched.size());
    Lesson first = firstDay.sched.get(0);
    assertEquals("10.09.2026#1#1", first.id);
    assertEquals("Електронне та електричне обладнання автомобілів (Л, 4.102.ауд.)",
        first.subject);
    assertEquals("Потік АТ-25-1, АТ-25-2", first.group);
    assertEquals("доцент Мельник Василь Миколайович", first.teacher);
    assertEquals(LocalDate.of(2026, 9, 10), first.startsAt.toLocalDate());
    assertEquals(8, first.startsAt.getHour());
    assertEquals(0, first.startsAt.getMinute());
    assertEquals(9, first.endsAt.getHour());
    assertEquals(20, first.endsAt.getMinute());
    assertEquals(ZoneId.of("Europe/Kiev"), first.startsAt.getZone());

    Lesson second = firstDay.sched.get(1);
    assertEquals("Автомобілі (Пр, 4.204.ауд.)", second.subject);
    assertNull(second.group);
  }

  @Test
  public void duplicateLessonNumbersGetDistinctIds() {
    List<Schedule> days = creator.creating(scheduleFixture);
    Schedule monday = days.get(2);
    assertEquals(LocalDate.of(2026, 9, 14), monday.sched.get(0).startsAt.toLocalDate());
    assertEquals(5, monday.sched.size());

    assertEquals("14.09.2026#2#1", monday.sched.get(0).id);
    assertEquals("(підгр. 1)", monday.sched.get(0).group);
    assertEquals("14.09.2026#2#2", monday.sched.get(1).id);
    assertEquals("(підгр. 2)", monday.sched.get(1).group);
  }

  @Test
  public void groupsLessonsByDayAndSortsByTime() {
    String xml = schedule(
        item("10.09.2026", "2", "09:30-10:50", "Фізика", "Лаб", "1.100.ауд.", "ІП-21")
            + item("10.09.2026", "1", "08:00-09:20", "Математика", "Пр", "1.101.ауд.", "ІП-21")
            + item("11.09.2026", "1", "08:00-09:20", "Історія", "Лек", "2.200.ауд.", "ІП-21"));

    List<Schedule> days = creator.creating(xml);

    assertEquals(2, days.size());
    assertEquals(2, days.get(0).sched.size());
    assertTrue(days.get(0).sched.get(0).subject.startsWith("Математика"));
    assertTrue(days.get(0).sched.get(1).subject.startsWith("Фізика"));
    assertEquals(1, days.get(1).sched.size());
    assertTrue(days.get(1).sched.get(0).subject.startsWith("Історія"));
  }

  @Test
  public void normalizesWhitespaceAndRemoteOnlineMarker() {
    String xml = schedule(
        "<item><date>10.09.2026</date><lesson_number>1</lesson_number>"
            + "<lesson_time>12:50-14:10</lesson_time>"
            + "<teacher>доцент Іваненко І.І.</teacher>"
            + "<teachers_add>асистент Петренко П.П.</teachers_add>"
            + "<title>Дисципліна\n   К1\u00A0</title>"
            + "<type>Пр</type><room>  </room><online>Так</online></item>");

    List<Schedule> days = creator.creating(xml);

    assertEquals(1, days.size());
    Lesson lesson = days.get(0).sched.get(0);
    assertEquals("Дисципліна К1 (Пр, дистанційно)", lesson.subject);
    assertEquals("доцент Іваненко І.І., асистент Петренко П.П.", lesson.teacher);
  }

  @Test
  public void selectsRequestedDayFromWeek() {
    String xml = schedule(
        item("10.09.2026", "1", "08:00-09:20", "Математика", "Пр", "1.101.ауд.", "ІП-21")
            + item("11.09.2026", "1", "08:00-09:20", "Історія", "Лек", "2.200.ауд.", "ІП-21"));

    Schedule selected = CreateSchedule.selectDay(creator.creating(xml),
        LocalDate.of(2026, 9, 11));

    assertEquals(1, selected.sched.size());
    assertTrue(selected.sched.get(0).subject.startsWith("Історія"));
  }

  @Test
  public void missingDayGivesEmptySchedule() {
    String xml = schedule(
        item("10.09.2026", "1", "08:00-09:20", "Математика", "Пр", "1.101.ауд.", "ІП-21"));

    Schedule missing = CreateSchedule.selectDay(creator.creating(xml),
        LocalDate.of(2026, 9, 13));

    assertTrue(missing.sched.isEmpty());
  }

  @Test
  public void lessonTimesUseUniversityZoneRegardlessOfDeviceZone() {
    TimeZone original = TimeZone.getDefault();
    try {
      // Телефон у Варшаві не має зсувати час пар ІФНТУНГ.
      TimeZone.setDefault(TimeZone.getTimeZone("Europe/Warsaw"));

      String xml = schedule(
          item("10.09.2026", "1", "08:00-09:20", "Математика", "Пр", "1.101.ауд.", "ІП-21"));

      Lesson lesson = creator.creating(xml).get(0).sched.get(0);

      assertEquals(Constants.UNIVERSITY_ZONE, lesson.startsAt.getZone());
      assertEquals(8, lesson.startsAt.getHour());
    } finally {
      TimeZone.setDefault(original);
    }
  }

  @Test
  public void parsingAndFormingExposeXmlItems() {
    List<String> records = creator.parsing(scheduleFixture);
    List<Lesson> lessons = creator.forming(records);

    assertEquals(27, records.size());
    assertEquals(27, lessons.size());
    assertEquals("10.09.2026#1#1", lessons.get(0).id);
    assertTrue(creator.parsing(" ").isEmpty());
  }

  @Test
  public void nothingFoundCodeGivesEmptySchedule() {
    String xml = "<psrozklad_export><error>"
        + "<error_message>За даним запитом нічого не знайдено</error_message>"
        + "<errorcode>-4</errorcode></error><code>-4</code></psrozklad_export>";

    assertTrue(creator.creating(xml).isEmpty());
  }

  @Test
  public void serverErrorAndMalformedXmlAreRejected() {
    String error = "<psrozklad_export><error>"
        + "<error_message>Об`єкт не знайдено</error_message>"
        + "<errorcode>-90</errorcode></error><code>-90</code></psrozklad_export>";
    try {
      creator.creating(error);
      fail("Очікувалася помилка сервера");
    } catch (IllegalStateException expected) {
      assertTrue(expected.getMessage().contains("Об`єкт не знайдено"));
    }

    try {
      creator.creating("<html><body>not schedule</body></html>");
      fail("Очікувалася відмова для HTML замість XML");
    } catch (IllegalStateException expected) {
      // очікувано: сервер повернув не XML розкладу
    }

    try {
      creator.creating("<psrozklad_export><roz_items><item>");
      fail("Очікувалася помилка розбору XML");
    } catch (IllegalStateException expected) {
      // очікувано: некоректний XML
    }

    try {
      creator.creating("  ");
      fail("Очікувалася помилка для порожньої відповіді");
    } catch (IllegalArgumentException expected) {
      // очікувано
    }
    assertTrue(creator.parsing("  ").isEmpty());
  }

  private static String schedule(String items) {
    return "<psrozklad_export><generation-date>2026-12-18T22:25:36</generation-date>"
        + "<roz_items>" + items + "</roz_items><code>0</code></psrozklad_export>";
  }

  private static String item(String date, String number, String time,
      String title, String type, String room, String group) {
    return "<item><object>АТ-25-2</object><date>" + date + "</date>"
        + "<lesson_number>" + number + "</lesson_number>"
        + "<lesson_time>" + time + "</lesson_time>"
        + "<teacher>доцент Іваненко І.І.</teacher>"
        + "<room>" + room + "</room>"
        + "<group>" + group + "</group>"
        + "<title>" + title + "</title>"
        + "<type>" + type + "</type></item>";
  }

  private static String readResource(String path) throws IOException {
    InputStream in = CreateScheduleTest.class.getResourceAsStream(path);
    if (in == null) {
      throw new IOException("Не знайдено тестовий ресурс " + path);
    }
    try {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      byte[] chunk = new byte[4096];
      int read;
      while ((read = in.read(chunk)) != -1) {
        buffer.write(chunk, 0, read);
      }
      return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    } finally {
      in.close();
    }
  }
}
