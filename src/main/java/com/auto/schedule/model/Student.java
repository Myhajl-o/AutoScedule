package com.auto.schedule.model;

import com.auto.schedule.constants.Constants;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Студент: розклад запитується за факультетом, курсом і групою.
 * Необов'язкова навчальна підгрупа (1 або 2) фільтрує заняття після розбору.
 */
public class Student extends UserData {

  /** Підгрупу не вибрано — показувати всі заняття. */
  public static final int SUBGROUP_NONE = 0;

  public String faculty;
  public String studyYear;
  public String group;

  /** Номер навчальної підгрупи (1 або 2) чи {@link #SUBGROUP_NONE}. */
  public int subgroup;

  public Student(String faculty, String studyYear, String group) {
    this(faculty, studyYear, group, SUBGROUP_NONE);
  }

  public Student(String faculty, String studyYear, String group, int subgroup) {
    super(UserRole.STUDENT);
    this.faculty = faculty;
    this.studyYear = studyYear;
    // Зберігаємо назву групи так, як її ввів користувач (лише обрізаємо
    // пробіли), без примусової зміни регістру.
    this.group = group == null ? null : group.trim();
    this.subgroup = normalizeSubgroup(subgroup);
  }

  /**
   * Відновлює студента зі списку
   * {@code [student, факультет, курс, група, підгрупа]} або зі старого
   * списку {@code [факультет, курс, група]}. Підгрупа необов'язкова.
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
    int subgroup = values.size() > offset + 3
        ? parseStoredSubgroup(values.get(offset + 3))
        : SUBGROUP_NONE;
    return new Student(faculty, studyYear, group, subgroup);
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
    List<String> values = new ArrayList<>(5);
    values.add(role.value());
    values.add(faculty);
    values.add(studyYear);
    values.add(group);
    if (subgroup > SUBGROUP_NONE) {
      values.add(String.valueOf(subgroup));
    }
    return values;
  }

  @Override
  public String describe() {
    String text = "Студент\nФакультет: " + nullToEmpty(Constants.facultyName(faculty))
        + "\nКурс: " + nullToEmpty(studyYear)
        + "\nГрупа: " + nullToEmpty(group);
    if (subgroup > SUBGROUP_NONE) {
      text += "\nПідгрупа: " + subgroup;
    }
    return text;
  }

  private static int normalizeSubgroup(int subgroup) {
    return subgroup == 1 || subgroup == 2 ? subgroup : SUBGROUP_NONE;
  }

  private static int parseStoredSubgroup(String value) {
    if (value == null) {
      return SUBGROUP_NONE;
    }
    String trimmed = value.trim();
    if ("1".equals(trimmed)) {
      return 1;
    }
    if ("2".equals(trimmed)) {
      return 2;
    }
    return SUBGROUP_NONE;
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
