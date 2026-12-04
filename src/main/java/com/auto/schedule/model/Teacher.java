package com.auto.schedule.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Викладач: розклад запитується за рядком з іменем.
 *
 * <p>Сервер приймає в полі {@code teacher} вільний текст — зазвичай
 * «Прізвище Ім'я» або «Прізвище* Ім'я». Тому окремих полів для прізвища
 * чи імені немає: зберігається рівно те, що ввів користувач.</p>
 */
public class Teacher extends UserData {

  public String name;

  public Teacher(String name) {
    super(UserRole.TEACHER);
    this.name = name;
  }

  /**
   * Відновлює викладача зі списку {@code [teacher, ім'я]}.
   *
   * @param values збережені дані
   * @return викладач або {@code null}, якщо список відсутній чи пошкоджений
   */
  public static Teacher fromValues(List<String> values) {
    if (values == null || values.isEmpty()) {
      return null;
    }

    int offset = 0;
    UserRole storedRole = UserRole.fromValue(values.get(0));
    if (storedRole == UserRole.TEACHER) {
      offset = 1;
    } else if (storedRole == UserRole.STUDENT) {
      return null;
    }

    if (values.size() <= offset) {
      return null;
    }

    String name = values.get(offset);
    if (name == null || name.trim().isEmpty()) {
      return null;
    }
    return new Teacher(name.trim());
  }

  @Override
  public Map<String, String> scheduleParams() {
    Map<String, String> params = new LinkedHashMap<>();
    params.put("faculty", "0");
    params.put("teacher", name == null ? "" : name);
    params.put("course", "0");
    params.put("group", "");
    return params;
  }

  @Override
  public List<String> toValues() {
    List<String> values = new ArrayList<>(2);
    values.add(role.value());
    values.add(name);
    return values;
  }

  @Override
  public String describe() {
    return "Викладач: " + (name == null ? "" : name);
  }
}
