package com.auto.schedule.constants;

import java.time.ZoneId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class Constants {

  public static final String domen = "https://dekanat.nung.edu.ua/cgi-bin/timetable.cgi";

  /**
   * Часовий пояс університету.
   *
   * <p>Сервер друкує час пар у місцевому часі Івано-Франківська. Трактувати
   * його через {@link ZoneId#systemDefault()} не можна: на телефоні з іншим
   * поясом (наприклад, Варшава) нагадування зсунулися б на годину.</p>
   */
  public static final ZoneId UNIVERSITY_ZONE = ZoneId.of("Europe/Kiev");

  /**
   * Факультети сервера: числовий id → назва для показу.
   *
   * <p>Порядок збережено таким, як у формі сервера. Саме id надсилається
   * в запиті розкладу, а назва використовується лише в інтерфейсі.</p>
   */
  public static final Map<String, String> FACULTIES;

  static {
    Map<String, String> faculties = new LinkedHashMap<>();
    faculties.put("1001", "Інститут гуманітарної підготовки та державного управління");
    faculties.put("1002", "Інститут нафтогазової інженерії");
    faculties.put("1003", "Інститут інженерної механіки та робототехніки");
    faculties.put("1006", "Факультет природничих наук");
    faculties.put("1007", "Інститут економіки та менеджменту");
    faculties.put("1011", "Інститут післядипломної освіти");
    faculties.put("1012", "Відділ аспірантури і докторантури");
    faculties.put("1013", "Центр міжнародної освіти");
    faculties.put("1015", "Факультет інформаційних технологій");
    faculties.put("1016", "Факультет автоматизації та енергетики");
    faculties.put("1017", "Інститут архітектури та будівництва `ІФНТУНГ-ДонНАБА`");
    FACULTIES = Collections.unmodifiableMap(faculties);
  }

  private Constants() {
    // утилітарний клас: лише константи
  }

  /**
   * Назва факультету для показу.
   *
   * @param id числовий id факультету
   * @return назва або сам id, якщо він невідомий; {@code null}, якщо id немає
   */
  public static String facultyName(String id) {
    if (id == null) {
      return null;
    }
    String name = FACULTIES.get(id.trim());
    return name == null ? id : name;
  }
}
