package com.auto.schedule.data;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Student;
import com.auto.schedule.model.UserData;

import java.util.Map;

/**
 * Отримує розклад студента з сервера «ПС-Розклад v.5.4».
 *
 * <p>Запит формується за факультетом, курсом і групою студента. Якщо
 * {@link Student#faculty} містить назву факультету, вона автоматично
 * зіставляється з числовим id у формі сервера.</p>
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
    fields.put("faculty", resolveFaculty(url, student.faculty));
    fields.putAll(student.scheduleParams());
  }
}
