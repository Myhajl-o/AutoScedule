package com.auto.schedule.data;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Teacher;
import com.auto.schedule.model.UserData;

import java.util.Map;

/**
 * Отримує розклад викладача з сервера «ПС-Розклад v.5.4».
 *
 * <p>Сервер шукає викладача за вільним рядком у полі {@code teacher},
 * тому надсилаємо рівно те, що ввів користувач (наприклад,
 * {@code "Петришин* Роман"}). Решта полів форми фіксована:
 * {@code faculty=0}, {@code course=0}, {@code group=}.</p>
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

    // Teacher.scheduleParams() уже містить faculty=0, teacher, course=0, group.
    fields.putAll(data.scheduleParams());
  }
}
