package com.auto.schedule.data;

import com.auto.schedule.model.UserData;

/**
 * Джерело XML-відповіді розкладу.
 *
 * <p>Інтерфейс відв'язує {@link RetrieveSchedule} від конкретного способу
 * отримання даних: зараз це {@link GetStudySchedule} для студента та
 * {@link GetTeacherSchedule} для викладача. Обидві реалізації самі знають
 * адресу сервера, тому викликачеві достатньо передати {@link UserData}
 * і діапазон дат.</p>
 */
public interface GetDataSchedule {

  /**
   * Повертає XML з розкладом.
   *
   * @param data  дані користувача, для якого потрібен розклад
   * @param range діапазон дат; не може бути {@code null}
   * @return XML-відповідь у вигляді рядка
   */
  String get(UserData data, ScheduleRange range);
}
