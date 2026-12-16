package com.auto.schedule.data;

import com.auto.schedule.model.Schedule;
import com.auto.schedule.model.UserData;
import com.auto.schedule.model.UserRole;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Отримує розклад із сервера: вибирає джерело за роллю користувача,
 * бере HTML-сторінку через {@link GetDataSchedule} і передає її на розбір
 * у {@link CreateSchedule}.
 *
 * <p>Відповідність «роль → джерело» зберігається в {@link EnumMap}, тому
 * додавання нової ролі не потребує ланцюжка {@code if/else}.</p>
 *
 * <p>Мережевий запит блокує потік — викликайте {@link #retrieve(UserData)}
 * з фонового потоку (наприклад, через {@code Executor}), а не з UI-потоку.</p>
 */
public class RetrieveSchedule {

  /** Джерела HTML-сторінки розкладу, ключ — роль користувача. */
  private final Map<UserRole, GetDataSchedule> getterSched;

  public RetrieveSchedule() {
    Map<UserRole, GetDataSchedule> sources = new EnumMap<>(UserRole.class);
    sources.put(UserRole.STUDENT, new GetStudySchedule());
    sources.put(UserRole.TEACHER, new GetTeacherSchedule());
    this.getterSched = Collections.unmodifiableMap(sources);
  }

  /**
   * Завантажує розклад за типовим діапазоном: сім днів починаючи зі
   * сьогодні, тобто {@code today .. today + 6}.
   *
   * @param user дані користувача; не можуть бути {@code null}
   * @return список днів; кожен {@link Schedule} містить заняття за один день
   * @throws IllegalArgumentException якщо дані або роль не задані
   * @throws IllegalStateException    якщо сервер недоступний або HTML не вдалося розібрати
   */
  public List<Schedule> retrieve(UserData user) {
    return retrieve(user, ScheduleRange.current());
  }

  /**
   * Завантажує розклад за вказаний діапазон дат.
   *
   * @param user  дані користувача; не можуть бути {@code null}
   * @param range діапазон дат; не може бути {@code null}
   * @return список днів; кожен {@link Schedule} містить заняття за один день
   * @throws IllegalArgumentException якщо дані, роль або діапазон не задані
   * @throws IllegalStateException    якщо сервер недоступний або HTML не вдалося розібрати
   */
  public List<Schedule> retrieve(UserData user, ScheduleRange range) {
    if (user == null) {
      throw new IllegalArgumentException("Дані користувача не задані");
    }
    if (user.role == null) {
      throw new IllegalArgumentException("Роль користувача не задана");
    }
    if (range == null) {
      throw new IllegalArgumentException("Діапазон дат розкладу не заданий");
    }

    GetDataSchedule source = getterSched.get(user.role);
    if (source == null) {
      throw new IllegalStateException("Немає джерела розкладу для ролі " + user.role);
    }

    String html = source.get(user, range);
    return new CreateSchedule().creating(html);
  }

  /**
   * Завантажує розклад на конкретний день.
   *
   * <p>Запит формується саме за цей день, тому попередньо завантажений
   * діапазон не потрібен.</p>
   *
   * @param user дані користувача
   * @param day  потрібний день; не може бути {@code null}
   * @return розклад за вказаний день; порожній, якщо цього дня занять немає
   */
  public Schedule retrieveDay(UserData user, LocalDate day) {
    if (day == null) {
      throw new IllegalArgumentException("Дата розкладу не задана");
    }
    return CreateSchedule.selectDay(retrieve(user, ScheduleRange.forDay(day)), day);
  }
}
