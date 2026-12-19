package com.auto.schedule.data;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Student;
import com.auto.schedule.model.UserData;

import java.util.Map;

/**
 * Отримує розклад студента з сервера «ПС-Розклад».
 *
 * <p>Запит експорту формується в режимі {@code group} за назвою групи
 * студента ({@code OBJ_name}). Дані факультету й курсу залишаються в
 * профілі для вибору групи в інтерфейсі.</p>
 *
 * <p>Мережеві виклики не можна робити в головному потоці Android —
 * викликайте з фонового потоку.</p>
 */
public class GetStudySchedule extends HttpSchedule {

  @Override
  protected String domen() {
    return Constants.domen;
  }

  @Override
  protected void fillFields(Map<String, String> fields, String url, UserData data) {
    if (!(data instanceof Student)) {
      throw new IllegalArgumentException(
          "GetStudySchedule очікує дані студента, отримано: " + data.getClass().getName());
    }

    Student student = (Student) data;
    fields.put("req_mode", MODE_GROUP);
    fields.put("OBJ_name", student.group == null ? "" : student.group);
  }
}
