package com.auto.schedule.model;

import com.auto.schedule.constants.Constants;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Студент: розклад запитується за факультетом, курсом і групою.
 */
public class Student extends UserData {

  public String faculty;
  public String studyYear;
  public String group;

  public Student(String faculty, String studyYear, String group) {
    super(UserRole.STUDENT);
    this.faculty = faculty;
    this.studyYear = studyYear;
    // Сервер очікує назву групи у верхньому регістрі, тому нормалізуємо
    // одразу в моделі — і для запиту, і для збереження, і для показу.
    this.group = group == null ? null : group.trim().toUpperCase(Locale.ROOT);
  }

  /**
   * Відновлює студента зі списку
   * {@code [student, факультет, курс, група]} або зі старого списку
   * {@code [факультет, курс, група]}.
   *
   * @param values збережені дані
   * @return студент або {@code null}, якщо список відсутній чи пошкоджений
   */
  public static Student fromValues(List<String> values) {
    if (values == null || values.isEmpty()) {
      return null;
    }

    int offset = 0;
    UserRole storedRole = UserRole.fromValue(values.get(0));
    if (storedRole == UserRole.STUDENT) {
      offset = 1;
    } else if (storedRole == UserRole.TEACHER) {
      return null;
    }

    if (values.size() < offset + 3) {
      return null;
    }

    String faculty = values.get(offset);
    String studyYear = values.get(offset + 1);
    String group = values.get(offset + 2);
    if (faculty == null || studyYear == null || group == null) {
      return null;
    }
    return new Student(faculty, studyYear, group);
  }

  @Override
  public Map<String, String> scheduleParams() {
    Map<String, String> params = new LinkedHashMap<>();
    params.put("teacher", "");
    params.put("course", studyYear == null ? "" : studyYear);
    params.put("group", group == null ? "" : group);
    return params;
  }

  @Override
  public List<String> toValues() {
    List<String> values = new ArrayList<>(4);
    values.add(role.value());
    values.add(faculty);
    values.add(studyYear);
    values.add(group);
    return values;
  }

  @Override
  public String describe() {
    return "Студент\nФакультет: " + nullToEmpty(Constants.facultyName(faculty))
        + "\nКурс: " + nullToEmpty(studyYear)
        + "\nГрупа: " + nullToEmpty(group);
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
