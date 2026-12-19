package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.auto.schedule.constants.Constants;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ObjectListParserTest {

  private static String groupsXml;
  private static String teachersXml;

  @BeforeClass
  public static void loadFixtures() throws Exception {
    groupsXml = readResource("/fixtures/groups.xml");
    teachersXml = readResource("/fixtures/teachers.xml");
  }

  @Test
  public void groupsAreFilteredToSelectedFacultyOnly() {
    List<String> groups = ObjectListParser.groupsForDepartment(
        groupsXml, "Факультет інформаційних технологій");

    assertEquals(59, groups.size());
    assertTrue(groups.contains("ІП-23-1"));
    assertTrue(groups.contains("КН-26-1"));
    assertFalse(groups.contains("АТ-25-2"));
  }

  @Test
  public void teachersAreFilteredToSelectedDepartmentOnly() {
    List<String> teachers = ObjectListParser.teachersForDepartment(
        teachersXml, "Автоматизації та комп`ютерно-інтегрованих технологій");

    assertEquals(17, teachers.size());
    assertTrue(teachers.contains("Борин В.С."));
    assertFalse(teachers.contains("Безанюк Я.В."));
  }

  @Test
  public void unknownDepartmentReturnsEmptyList() {
    assertTrue(ObjectListParser.groupsForDepartment(groupsXml, "Невідомий факультет").isEmpty());
    assertTrue(ObjectListParser.teachersForDepartment(teachersXml, "Невідома кафедра").isEmpty());
  }

  @Test
  public void emptyOrMalformedXmlIsHandled() {
    assertTrue(ObjectListParser.groupsForDepartment(null, "ФІТ").isEmpty());
    assertTrue(ObjectListParser.groupsForDepartment(groupsXml, " ").isEmpty());

    try {
      ObjectListParser.groupsForDepartment("<html><body>not xml</html>", "ФІТ");
      fail("Очікувалася помилка розбору");
    } catch (IllegalStateException expected) {
      // очікувано: сервер міг повернути HTML замість XML
    }
  }

  @Test
  public void departmentConstantsMatchTeacherFixture() {
    List<String> expected = new ArrayList<>();
    Matcher matcher = Pattern.compile("<department name=\"([^\"]+)\">")
        .matcher(teachersXml);
    while (matcher.find()) {
      expected.add(matcher.group(1));
    }

    assertEquals(35, expected.size());
    assertEquals(expected, Constants.DEPARTMENTS);
  }

  private static String readResource(String path) throws IOException {
    InputStream in = ObjectListParserTest.class.getResourceAsStream(path);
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
