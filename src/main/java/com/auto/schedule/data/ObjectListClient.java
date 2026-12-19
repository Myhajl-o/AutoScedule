package com.auto.schedule.data;

import com.auto.schedule.constants.Constants;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Запити до CGI-експорту для переліку об'єктів ({@code req_type=obj_list}).
 *
 * <p>Сервер повертає XML з усіма факультетами/кафедрами незалежно від
 * додаткових параметрів, тому фільтрація виконується вже на клієнті
 * ({@link ObjectListParser}). Повний перелік груп чи викладачів у
 * пам'яті не зберігається: розібраний XML одразу відкидається, а
 * викликач отримує лише потрібний підрозділ.</p>
 */
public class ObjectListClient {

  /** Режим переліку груп. */
  static final String MODE_GROUP = "group";

  /** Режим переліку викладачів. */
  static final String MODE_TEACHER = "teacher";

  private static final String CODING_MODE = "WINDOWS-1251";

  /**
   * Завантажує XML з переліком усіх груп.
   *
   * @return XML-відповідь сервера
   */
  public String fetchGroups() {
    return HttpSchedule.getText(buildUrl(MODE_GROUP));
  }

  /**
   * Завантажує XML з переліком усіх викладачів.
   *
   * @return XML-відповідь сервера
   */
  public String fetchTeachers() {
    return HttpSchedule.getText(buildUrl(MODE_TEACHER));
  }

  /**
   * Формує адресу запиту {@code obj_list}.
   *
   * @param mode {@link #MODE_GROUP} або {@link #MODE_TEACHER}
   * @return повна адреса GET-запиту
   */
  String buildUrl(String mode) {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("req_type", "obj_list");
    fields.put("req_mode", mode);
    fields.put("req_format", "xml");
    fields.put("coding_mode", CODING_MODE);

    String base = HttpSchedule.buildUrl(Constants.domen);
    return base + (base.contains("?") ? "&" : "?") + HttpSchedule.buildQuery(fields);
  }
}
