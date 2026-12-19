package com.auto.schedule.data;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Teacher;
import com.auto.schedule.model.UserData;

import java.util.Map;

/**
 * Отримує розклад викладача з сервера «ПС-Розклад».
 *
 * <p>Запит експорту формується в режимі {@code teacher} за ПІБ викладача
 * ({@code OBJ_name}). Надсилаємо рівно те, що ввів користувач (наприклад,
 * {@code "Петришин* Роман"}).</p>
 *
 * <p>Мережеві виклики не можна робити в головному потоці Android —
 * викликайте з фонового потоку.</p>
 */
public class GetTeacherSchedule extends HttpSchedule {

  @Override
  protected String domen() {
    return Constants.domen;
  }

  @Override
  protected void fillFields(Map<String, String> fields, String url, UserData data) {
    if (!(data instanceof Teacher)) {
      throw new IllegalArgumentException(
          "GetTeacherSchedule очікує дані викладача, отримано: " + data.getClass().getName());
    }

    Teacher teacher = (Teacher) data;
    fields.put("req_mode", MODE_TEACHER);
    fields.put("OBJ_name", teacher.name == null ? "" : teacher.name);
  }
}
