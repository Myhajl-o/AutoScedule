package com.auto.schedule.ui;

import android.app.Activity;

import com.auto.schedule.data.CreateSchedule;
import com.auto.schedule.model.Schedule;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Показує розклад лише на поточний день.
 *
 * <p>День вибирається з тижневого розкладу, який завантажує головний
 * екран. Якщо на сьогодні занять немає, показується порожній день.</p>
 */
public class ShowScheduleForDay extends ShowScheduleForWeek {

  public ShowScheduleForDay(Activity activity) {
    super(activity);
  }

  @Override
  public void show(List<Schedule> schedule) {
    if (schedule == null) {
      return;
    }

    Schedule today = CreateSchedule.selectDay(schedule, LocalDate.now());
    super.show(Collections.singletonList(today));
  }
}
