package com.auto.schedule.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.constants.Constants;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class UserDataTest {

  @Test
  public void studentRoundTripKeepsRoleAndFields() {
    Student student = new Student("1015", "2", "ІП-21");

    List<String> values = student.toValues();
    assertEquals(Arrays.asList("student", "1015", "2", "ІП-21"), values);

    UserData restored = UserData.fromValues(values);
    assertTrue(restored instanceof Student);
    Student copy = (Student) restored;
    assertEquals("1015", copy.faculty);
    assertEquals("2", copy.studyYear);
    assertEquals("ІП-21", copy.group);
    assertEquals(UserRole.STUDENT, copy.role);
  }

  @Test
  public void legacyStudentValuesAreStillSupported() {
    UserData restored = UserData.fromValues(Arrays.asList("1015", "2", "ІП-21"));

    assertTrue(restored instanceof Student);
    assertEquals(UserRole.STUDENT, restored.role);
    assertEquals("ІП-21", ((Student) restored).group);
    assertEquals(Student.SUBGROUP_NONE, ((Student) restored).subgroup);
  }

  @Test
  public void studentRoundTripKeepsOptionalSubgroup() {
    Student student = new Student("1015", "2", "ІП-21", 2);

    assertEquals(Arrays.asList("student", "1015", "2", "ІП-21", "2"),
        student.toValues());

    Student restored = (Student) UserData.fromValues(
        Arrays.asList("student", "1015", "2", "ІП-21", "2"));
    assertEquals(2, restored.subgroup);

    Student legacy = (Student) UserData.fromValues(
        Arrays.asList("1015", "2", "ІП-21", "1"));
    assertEquals(1, legacy.subgroup);
  }

  @Test
  public void studentIgnoresUnsupportedSubgroupValue() {
    assertEquals(Student.SUBGROUP_NONE,
        new Student("1015", "2", "ІП-21", 3).subgroup);
    assertEquals(Student.SUBGROUP_NONE,
        ((Student) UserData.fromValues(
            Arrays.asList("student", "1015", "2", "ІП-21", "3"))).subgroup);
  }

  @Test
  public void studentGroupPreservesInputCase() {
    Student student = new Student("1015", "2", " іп-21 ");

    assertEquals("іп-21", student.group);
    assertEquals("іп-21", student.scheduleParams().get("group"));
    assertEquals("іп-21", student.toValues().get(3));
  }

  @Test
  public void studentDescribeShowsFacultyName() {
    Student student = new Student("1017", "2", "ІП-21");

    assertTrue(student.describe().contains(
        "Інститут архітектури та будівництва `ІФНТУНГ-ДонНАБА`"));
  }

  @Test
  public void facultiesMatchServerList() {
    assertEquals(11, Constants.FACULTIES.size());
    assertEquals("Факультет інформаційних технологій",
        Constants.facultyName("1015"));
    assertNull(Constants.facultyName(null));
  }

  @Test
  public void studentScheduleParamsMatchServerForm() {
    Map<String, String> params = new Student("1015", "2", "ІП-21").scheduleParams();

    assertEquals("", params.get("teacher"));
    assertEquals("2", params.get("course"));
    assertEquals("ІП-21", params.get("group"));
    assertNull(params.get("faculty"));
  }

  @Test
  public void teacherRoundTripKeepsRawName() {
    Teacher teacher = new Teacher("Петришин* Роман");

    List<String> values = teacher.toValues();
    assertEquals(Arrays.asList("teacher", "Петришин* Роман"), values);

    UserData restored = UserData.fromValues(values);
    assertTrue(restored instanceof Teacher);
    assertEquals("Петришин* Роман", ((Teacher) restored).name);
    assertEquals(UserRole.TEACHER, restored.role);
  }

  @Test
  public void teacherScheduleParamsMatchServerForm() {
    Map<String, String> params = new Teacher("Петришин* Роман").scheduleParams();

    assertEquals("0", params.get("faculty"));
    assertEquals("Петришин* Роман", params.get("teacher"));
    assertEquals("0", params.get("course"));
    assertEquals("", params.get("group"));
  }

  @Test
  public void malformedValuesAreRejected() {
    assertNull(UserData.fromValues(null));
    assertNull(UserData.fromValues(Arrays.asList()));
    assertNull(UserData.fromValues(Arrays.asList("student", "1015")));
    assertNull(UserData.fromValues(Arrays.asList("teacher")));
    assertNull(UserData.fromValues(Arrays.asList("1015", "2")));
  }
}
