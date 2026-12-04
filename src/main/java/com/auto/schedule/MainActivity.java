package com.auto.schedule;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.auto.schedule.data.RetrieveSchedule;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Schedule;
import com.auto.schedule.model.UserData;
import com.auto.schedule.reminder.ReminderReceiver;
import com.auto.schedule.ui.Registration;
import com.auto.schedule.ui.ShowScheduleForDay;
import com.auto.schedule.ui.ShowScheduleForWeek;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Головний екран застосунку.
 *
 * <p>Містить три дії: показати розклад на поточний день, показати весь
 * тиждень і оновити розклад. При першому запуску автоматично відкривається
 * реєстрація, де користувач вибирає роль — студента або викладача.</p>
 *
 * <p>Інтерфейс працює з тижневим розкладом ({@code List<Schedule>}), а
 * нагадування — лише з денним ({@code Schedule}). Після кожного оновлення
 * тиждень зберігається для UI, а потрібний день — окремо для нагадувань.</p>
 */
public class MainActivity extends Activity {

  private static final DateTimeFormatter STAMP_FORMAT =
      DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

  /** Код запиту дозволу на повідомлення (Android 13+). */
  private static final int REQUEST_NOTIFICATIONS = 1;

  /** Дані користувача, для якого завантажується розклад. */
  private UserData data;

  /** Останній завантажений тижневий розклад. */
  private List<Schedule> week;

  private TextView status;
  private Button updateButton;

  /** Захищає від паралельних мережевих оновлень. */
  private boolean loading;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);

    status = findViewById(R.id.status);
    updateButton = findViewById(R.id.btn_update_schedule);

    findViewById(R.id.btn_show_day).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        showDay();
      }
    });

    findViewById(R.id.btn_show_week).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        showWeek();
      }
    });

    updateButton.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        updateSchedule();
      }
    });

    loader();
    draving();

    ReminderReceiver.scheduleDaily(this);
    requestNotificationPermission();
    warnIfNotificationsDisabled();

    if (data == null) {
      startRegistration();
    } else {
      // Показуємо збережений тиждень одразу, а свіжий підтягуємо у фоні.
      refreshWeek(true);
    }
  }

  // ------------------------------------------------------------------
  // Дані
  // ------------------------------------------------------------------

  /** Підтягує збережені дані з локального сховища. */
  private void loader() {
    data = UserData.fromValues(Storage.loadUserData(this));
    week = Storage.loadScheduleFW(this);
  }

  /** Перемальовує рядок стану під кнопками. */
  private void draving() {
    StringBuilder text = new StringBuilder();
    if (data == null) {
      text.append("Дані користувача: не задано");
    } else {
      text.append(data.describe());
    }

    text.append('\n');
    if (week == null) {
      text.append("Розклад: не завантажено");
    } else {
      int days = week.size();
      int lessons = 0;
      ZonedDateTime updated = null;
      for (Schedule day : week) {
        if (day == null) {
          continue;
        }
        if (day.sched != null) {
          lessons += day.sched.size();
        }
        if (updated == null) {
          updated = day.updateTime;
        }
      }
      text.append("Розклад: ").append(days)
          .append(days == 1 ? " день" : " днів")
          .append(", ").append(lessons)
          .append(lessons == 1 ? " заняття" : " занять");
      if (updated != null) {
        text.append("\nОновлено: ").append(STAMP_FORMAT.format(updated));
      }
    }

    status.setText(text.toString());
  }

  // ------------------------------------------------------------------
  // Дії кнопок
  // ------------------------------------------------------------------

  private void showDay() {
    if (week == null) {
      toast("Спочатку оновіть розклад");
      return;
    }
    new ShowScheduleForDay(this).show(week);
  }

  private void showWeek() {
    if (week == null) {
      toast("Спочатку оновіть розклад");
      return;
    }
    new ShowScheduleForWeek(this).show(week);
  }

  private void updateSchedule() {
    if (data == null) {
      startRegistration();
      return;
    }
    refreshWeek(false);
  }

  /** Відкриває реєстрацію лише тоді, коли даних користувача ще немає. */
  private void startRegistration() {
    new Thread(new Runnable() {
      @Override
      public void run() {
        final UserData entered = new Registration(MainActivity.this).regist();
        runOnUiThread(new Runnable() {
          @Override
          public void run() {
            if (entered == null) {
              toast("Реєстрацію скасовано");
              draving();
              return;
            }
            data = entered;
            Storage.saveUserData(MainActivity.this, entered.toValues());
            draving();
            toast("Дані збережено");
            refreshWeek(true);
          }
        });
      }
    }, "registration").start();
  }

  /**
   * Завантажує тижневий розклад і зберігає його для UI та нагадувань.
   *
   * @param silent {@code true} — не показувати повідомлення про помилку
   *               (фонове оновлення під час відкриття застосунку)
   */
  private void refreshWeek(final boolean silent) {
    if (loading) {
      return;
    }

    final UserData requestData = data;
    loading = true;
    updateButton.setEnabled(false);
    if (!silent) {
      status.setText("Завантаження розкладу...");
    }

    new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          final List<Schedule> fetched = new RetrieveSchedule().retrieve(requestData);
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              week = fetched;
              Storage.saveScheduleFW(MainActivity.this, week);
              ReminderReceiver.scheduleFromWeek(MainActivity.this, week);
              loading = false;
              updateButton.setEnabled(true);
              draving();
              if (!silent) {
                toast("Розклад оновлено: " + week.size()
                    + (week.size() == 1 ? " день" : " днів"));
              }
            }
          });
        } catch (final RuntimeException e) {
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              loading = false;
              updateButton.setEnabled(true);
              draving();
              if (!silent) {
                toast("Не вдалося оновити розклад: " + e.getMessage());
              }
            }
          });
        }
      }
    }, "update-schedule").start();
  }

  // ------------------------------------------------------------------
  // Дрібне
  // ------------------------------------------------------------------

  /** Android 13+ вимагає явного дозволу на показ повідомлень. */
  private void requestNotificationPermission() {
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
            != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},
          REQUEST_NOTIFICATIONS);
    }
  }

  /** На Android 12 і нижче дозвіл видається в налаштуваннях, а не запитом. */
  private void warnIfNotificationsDisabled() {
    if (Build.VERSION.SDK_INT >= 33) {
      return;
    }
    NotificationManager manager = (NotificationManager)
        getSystemService(NOTIFICATION_SERVICE);
    if (manager != null && !manager.areNotificationsEnabled()) {
      toast("Повідомлення вимкнено: нагадування не з'являться");
    }
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQUEST_NOTIFICATIONS
        && (grantResults.length == 0
            || grantResults[0] != PackageManager.PERMISSION_GRANTED)) {
      toast("Повідомлення вимкнено: нагадування не з'являться");
    }
  }

  private void toast(String text) {
    Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
  }
}
