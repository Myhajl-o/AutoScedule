package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Student;
import com.auto.schedule.model.Teacher;

import org.junit.Test;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

public class HttpScheduleTest {

  private static final ScheduleRange SEPTEMBER = ScheduleRange.of(
      LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 16));

  @Test
  public void groupRequestUsesExportCgiFormWithGroupName() throws Exception {
    HttpSchedule source = new GetStudySchedule();

    String url = source.buildRequestUrl(new Student("1016", "1", "АТ-25-2"), SEPTEMBER);

    assertTrue(url.startsWith(Constants.domen + "?"));
    assertTrue(Constants.domen.endsWith("/timetable_export.cgi"));

    Map<String, String> query = parseQuery(url);
    assertEquals("rozklad", query.get("req_type"));
    assertEquals("group", query.get("req_mode"));
    assertEquals("xml", query.get("req_format"));
    assertEquals("separated", query.get("ros_text"));
    assertEquals("yes", query.get("all_stream_components"));
    assertEquals("WINDOWS-1251", query.get("coding_mode"));
    assertEquals("10.09.2026", query.get("begin_date"));
    assertEquals("16.09.2026", query.get("end_date"));
    assertEquals("АТ-25-2", query.get("OBJ_name"));

    assertFalse(query.containsKey("faculty"));
    assertFalse(query.containsKey("course"));
    assertFalse(query.containsKey("group"));
    assertFalse(query.containsKey("teacher"));
  }

  @Test
  public void teacherRequestUsesExportCgiFormWithTeacherName() throws Exception {
    HttpSchedule source = new GetTeacherSchedule();

    String url = source.buildRequestUrl(new Teacher("Борин В.С."), SEPTEMBER);

    assertTrue(url.startsWith(Constants.domen + "?"));

    Map<String, String> query = parseQuery(url);
    assertEquals("rozklad", query.get("req_type"));
    assertEquals("teacher", query.get("req_mode"));
    assertEquals("xml", query.get("req_format"));
    assertEquals("separated", query.get("ros_text"));
    assertEquals("yes", query.get("all_stream_components"));
    assertEquals("WINDOWS-1251", query.get("coding_mode"));
    assertEquals("10.09.2026", query.get("begin_date"));
    assertEquals("16.09.2026", query.get("end_date"));
    assertEquals("Борин В.С.", query.get("OBJ_name"));
    assertFalse(query.containsKey("faculty"));
    assertFalse(query.containsKey("teacher"));
  }

  @Test
  public void formAnchorIsNotSentInRequestUrl() {
    HttpSchedule source = new GetStudySchedule() {
      @Override
      protected String domen() {
        return Constants.domen + "#form_begin";
      }
    };

    String url = source.buildRequestUrl(new Student("1016", "1", "АТ-25-2"), SEPTEMBER);

    assertFalse(url.contains("#"));
    assertTrue(url.startsWith(Constants.domen + "?"));
  }

  private static Map<String, String> parseQuery(String url) throws UnsupportedEncodingException {
    int question = url.indexOf('?');
    assertTrue(question >= 0);
    Map<String, String> result = new LinkedHashMap<>();
    for (String pair : url.substring(question + 1).split("&")) {
      String[] parts = pair.split("=", 2);
      String key = URLDecoder.decode(parts[0], "windows-1251");
      String value = parts.length > 1
          ? URLDecoder.decode(parts[1], "windows-1251")
          : "";
      result.put(key, value);
    }
    return result;
  }
}
