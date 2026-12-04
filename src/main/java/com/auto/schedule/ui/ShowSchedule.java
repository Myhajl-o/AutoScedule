package com.auto.schedule.ui;

import com.auto.schedule.model.Schedule;

import java.util.List;

/**
 * Показ розкладу користувачу.
 *
 * <p>Інтерфейс відв'язує головний екран від конкретного подання: день і
 * тиждень мають однаковий контракт, але по-різному вибирають заняття.</p>
 */
public interface ShowSchedule {

  /**
   * Показує розклад.
   *
   * @param schedule тижневий розклад; кожен елемент — один день
   */
  void show(List<Schedule> schedule);
}
