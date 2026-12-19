package com.auto.schedule.constants;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Constants {

  /**
   * Адреса CGI-експорту «ПС-Розклад» (форма описана на
   * {@code timetable_export.cgi#form_begin}).
   */
  public static final String domen = "https://dekanat.nung.edu.ua/cgi-bin/timetable_export.cgi";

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

  /**
   * Кафедри сервера в тому порядку, у якому їх віддає {@code obj_list}
   * для викладачів.
   *
   * <p>Список зберігається в пам'яті так само, як і {@link #FACULTIES}:
   * він потрібен для випадаючого списку кафедр, поки користувач не
   * вибере конкретну. Викладачів у пам'яті не тримаємо — вони
   * завантажуються лише для вибраної кафедри.</p>
   */
  public static final List<String> DEPARTMENTS;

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

    List<String> departments = new ArrayList<>();
    departments.add("Автоматизації та комп`ютерно-інтегрованих технологій");
    departments.add("Автомобільного транспорту");
    departments.add("Англійської мови");
    departments.add("Архітектури та містобудування");
    departments.add("Будівельних конструкцій‚ будівель та споруд");
    departments.add("Будівництва");
    departments.add("Буріння свердловин");
    departments.add("Видобування нафти і газу");
    departments.add("Військової підготовки");
    departments.add("Геодезії та землеустрою");
    departments.add("Геології та розвідки нафтових і газових родовищ");
    departments.add("Документознавства та інформаційної діяльності");
    departments.add("Екології");
    departments.add("Електричної інженерії");
    departments.add("Інженерії програмного забезпечення");
    departments.add("Інженерних мереж");
    departments.add("Інформаційно-вимірювальних технологій та енергетичного менеджменту");
    departments.add("Інформаційно-телекомунікаційних технологій та систем");
    departments.add("Комп`ютеризованого машинобудування");
    departments.add("Комп`ютерних систем і мереж");
    departments.add("Менеджменту та адміністрування");
    departments.add("Нафтогазових машин та обладнання");
    departments.add("Нафтогазової геофізики");
    departments.add("Підприємництва та маркетингу");
    departments.add("Прикладної економіки");
    departments.add("Публічного управління‚ адміністрування і національної безпеки");
    departments.add("Суспільних наук");
    departments.add("Технічної механіки, інженерної та комп`ютерної графіки");
    departments.add("Технології захисту навколишнього середовища та безпеки праці");
    departments.add("Транспортування та зберігання енергоносіїв");
    departments.add("Туризму, рекреації та регіонального розвитку");
    departments.add("Фізико-математичних наук");
    departments.add("Фізичного виховання та спорту");
    departments.add("Філології та перекладу");
    departments.add("Фінансів, обліку та оподаткування");
    DEPARTMENTS = Collections.unmodifiableList(departments);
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
