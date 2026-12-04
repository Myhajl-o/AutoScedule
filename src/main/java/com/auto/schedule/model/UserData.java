package com.auto.schedule.model;

import java.util.List;
import java.util.Map;

/**
 * Базові дані користувача, для якого запитується розклад.
 *
 * <p>Спільним для всіх типів користувачів є {@link #role}. Решта полів і
 * спосіб формування запиту визначаються в нащадках: {@link Student} має
 * факультет, курс і групу, а {@link Teacher} — лише рядок з іменем.</p>
 *
 * <p>Завдяки абстрактним методам транспортний шар не знає, з яким саме
 * типом користувача працює: {@code RetrieveSchedule} вибирає джерело за
 * {@link #role}, а джерело бере поля форми з {@link #scheduleParams()}.</p>
 */
public abstract class UserData {

  /** Роль користувача — ключ для вибору джерела розкладу. */
  public UserRole role;

  protected UserData(UserRole role) {
    this.role = role;
  }

  /**
   * Поля HTML-форми, які цей тип користувача надсилає серверу розкладу.
   *
   * <p>Ключ — ім'я поля форми, значення — його значення. Порядок полів
   * зберігається, тому доцільно повертати {@link java.util.LinkedHashMap}.</p>
   *
   * @return поля форми; ніколи не {@code null}
   */
  public abstract Map<String, String> scheduleParams();

  /**
   * Подання даних для збереження у локальному сховищі.
   *
   * <p>Першим елементом завжди йде {@link UserRole#value()}, тому
   * {@link #fromValues(List)} може відновити правильний підклас.</p>
   *
   * @return список рядків із полями цього типу користувача
   */
  public abstract List<String> toValues();

  /**
   * Опис даних для рядка стану головного екрана.
   *
   * @return текст без завершального переводу рядка
   */
  public abstract String describe();

  /**
   * Відновлює дані користувача зі збереженого списку.
   *
   * <p>Підтримується й старий формат без ролі
   * ({@code [факультет, курс, група]}): такі дані трактуються як студент,
   * щоб після оновлення застосунку не втратити налаштування.</p>
   *
   * @param values збережені дані
   * @return дані користувача або {@code null}, якщо список відсутній чи пошкоджений
   */
  public static UserData fromValues(List<String> values) {
    if (values == null || values.isEmpty()) {
      return null;
    }

    UserRole storedRole = UserRole.fromValue(values.get(0));
    if (storedRole == UserRole.TEACHER) {
      return Teacher.fromValues(values);
    }
    if (storedRole == UserRole.STUDENT) {
      return Student.fromValues(values);
    }

    // Старий формат: роль ще не зберігалася, тому це дані студента.
    return Student.fromValues(values);
  }
}
