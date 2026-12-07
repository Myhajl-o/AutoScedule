package com.auto.schedule;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.auto.schedule.data.RetrieveSchedule;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Schedule;
import com.auto.schedule.model.UserData;
import com.auto.schedule.model.UserRole;
import com.auto.schedule.reminder.ReminderReceiver;
import com.auto.schedule.ui.InputTeacherData;
import com.auto.schedule.ui.InputUserData;
import com.auto.schedule.ui.Registration;
import com.auto.schedule.ui.ScheduleActivity;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Головний екран застосунку.
 *
 * <p>Зверху — логотип, назва університету та кнопка профілю, знизу — три
 * дії: показати розклад на поточний день, показати весь тиждень і оновити
 * розклад. При першому запуску автоматично відкривається реєстрація, де
 * користувач вибирає роль — студента або викладача.</p>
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

  /** Пауза перед польотом логотипа з центру в шапку. */
  private static final long SPLASH_HOLD_MS = 600L;

  /** Тривалість польоту логотипа. */
  private static final long SPLASH_FLIGHT_MS = 550L;

  /** Тривалість зникнення шару стартового екрана. */
  private static final long SPLASH_FADE_MS = 200L;

  /** Дані користувача, для якого завантажується розклад. */
  private UserData data;

  /** Останній завантажений тижневий розклад. */
  private List<Schedule> week;

  /** Текст, який показується у профілі користувача. */
  private String statusText = "";

  /** Логотип у шапці, який показується після польоту зі стартового екрана. */
  private View headerLogo;

  /** Шар стартового екрана та логотип, що летить. */
  private View splashOverlay;
  private View splashLogo;

  private Button updateButton;

  /** Захищає від паралельних мережевих оновлень. */
  private boolean loading;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);

    headerLogo = findViewById(R.id.header_logo);
    splashOverlay = findViewById(R.id.splash_overlay);
    splashLogo = findViewById(R.id.splash_logo);

    updateButton = findViewById(R.id.btn_update_schedule);

    findViewById(R.id.btn_profile).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        showProfile();
      }
    });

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

    // Показуємо збережений тиждень одразу, а свіжий підтягуємо у фоні.
    if (data != null) {
      refreshWeek(true);
    }

    final Runnable afterSplash = new Runnable() {
      @Override
      public void run() {
        requestNotificationPermission();
        warnIfNotificationsDisabled();

        if (data == null) {
          startRegistration();
        }
      }
    };

    if (savedInstanceState == null) {
      playSplash(afterSplash);
    } else {
      afterSplash.run();
    }
  }

  @Override
  protected void onResume() {
    super.onResume();

    // Фонові job оновлюють тиждень у сховищі. Підхоплюємо ці зміни при
    // поверненні в застосунок і додатково запускаємо тихе оновлення.
    if (data != null) {
      week = Storage.loadScheduleFW(this);
      draving();
      refreshWeek(true);
    }
  }

  // ------------------------------------------------------------------
  // Стартовий екран
  // ------------------------------------------------------------------

  /**
   * Показує стартовий екран і переносить логотип у шапку.
   *
   * @param onFinished дія, яку треба виконати після зникнення стартового екрана
   */
  private void playSplash(final Runnable onFinished) {
    splashOverlay.setVisibility(View.VISIBLE);
    headerLogo.setAlpha(0f);

    // Чекаємо першого layout, щоб знати точну позицію логотипа в шапці.
    splashOverlay.getViewTreeObserver().addOnPreDrawListener(
        new ViewTreeObserver.OnPreDrawListener() {
          @Override
          public boolean onPreDraw() {
            splashOverlay.getViewTreeObserver().removeOnPreDrawListener(this);

            splashOverlay.postDelayed(new Runnable() {
              @Override
              public void run() {
                if (!isFinishing() && !isDestroyed()) {
                  flyLogoToHeader(onFinished);
                }
              }
            }, SPLASH_HOLD_MS);

            return true;
          }
        });
  }

  /** Анімує логотип з центру в його місце в шапці. */
  private void flyLogoToHeader(final Runnable onFinished) {
    int[] headerLocation = new int[2];
    int[] splashLocation = new int[2];
    headerLogo.getLocationInWindow(headerLocation);
    splashLogo.getLocationInWindow(splashLocation);

    float headerCenterX = headerLocation[0] + headerLogo.getWidth() / 2f;
    float headerCenterY = headerLocation[1] + headerLogo.getHeight() / 2f;
    float splashCenterX = splashLocation[0] + splashLogo.getWidth() / 2f;
    float splashCenterY = splashLocation[1] + splashLogo.getHeight() / 2f;

    splashLogo.animate()
        .translationX(headerCenterX - splashCenterX)
        .translationY(headerCenterY - splashCenterY)
        .setDuration(SPLASH_FLIGHT_MS)
        .setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f))
        .withEndAction(new Runnable() {
          @Override
          public void run() {
            if (isFinishing() || isDestroyed()) {
              return;
            }

            // Логотип уже на місці: показуємо справжній і прибираємо шар.
            headerLogo.setAlpha(1f);
            splashOverlay.animate()
                .alpha(0f)
                .setDuration(SPLASH_FADE_MS)
                .withEndAction(new Runnable() {
                  @Override
                  public void run() {
                    splashOverlay.setVisibility(View.GONE);
                    if (!isFinishing() && !isDestroyed()) {
                      onFinished.run();
                    }
                  }
                })
                .start();
          }
        })
        .start();
  }

  // ------------------------------------------------------------------
  // Дані
  // ------------------------------------------------------------------

  /** Підтягує збережені дані з локального сховища. */
  private void loader() {
    data = UserData.fromValues(Storage.loadUserData(this));
    week = Storage.loadScheduleFW(this);
  }

  /** Оновлює текст, який показується у вікні профілю. */
  private void draving() {
    StringBuilder text = new StringBuilder();
    if (data == null) {
      text.append("Дані користувача: не задано");
    } else {
      text.append(data.describe());
    }

    text.append('\n');
    if (loading) {
      text.append("Завантаження розкладу...");
    } else if (week == null) {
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

    statusText = text.toString();
  }

  // ------------------------------------------------------------------
  // Профіль користувача
  // ------------------------------------------------------------------

  /** Відкриває вікно профілю з даними користувача та двома діями. */
  private void showProfile() {
    draving();

    View content = getLayoutInflater().inflate(R.layout.dialog_profile, null);
    TextView info = content.findViewById(R.id.profile_info);
    info.setText(statusText);

    final AlertDialog dialog = new AlertDialog.Builder(this, R.style.AutoSchedule_DialogTheme)
        .setTitle(R.string.dialog_profile_title)
        .setView(content)
        .create();

    content.findViewById(R.id.btn_change_status).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        dialog.dismiss();
        changeStatus();
      }
    });

    content.findViewById(R.id.btn_change_data).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        dialog.dismiss();
        changeData();
      }
    });

    dialog.show();

    Window window = dialog.getWindow();
    if (window != null) {
      DisplayMetrics metrics = getResources().getDisplayMetrics();
      window.setLayout((int) (metrics.widthPixels * 0.92f),
          WindowManager.LayoutParams.WRAP_CONTENT);
    }
  }

  /** Змінює роль користувача (студент/викладач) і його дані. */
  private void changeStatus() {
    if (data == null) {
      startRegistration();
      return;
    }

    final UserRole currentRole = data.role;
    new Thread(new Runnable() {
      @Override
      public void run() {
        final UserData entered = new Registration(MainActivity.this).regist(currentRole);
        runOnUiThread(new Runnable() {
          @Override
          public void run() {
            applyUserData(entered);
          }
        });
      }
    }, "change-status").start();
  }

  /** Редагує дані поточної ролі, не змінюючи її. */
  private void changeData() {
    if (data == null) {
      startRegistration();
      return;
    }

    final UserRole role = data.role;
    new Thread(new Runnable() {
      @Override
      public void run() {
        final UserData entered;
        if (role == UserRole.TEACHER) {
          entered = new InputTeacherData(MainActivity.this).input();
        } else {
          entered = new InputUserData(MainActivity.this).input();
        }
        runOnUiThread(new Runnable() {
          @Override
          public void run() {
            applyUserData(entered);
          }
        });
      }
    }, "change-data").start();
  }

  /**
   * Зберігає нові дані користувача і перезавантажує розклад.
   *
   * <p>Старий тиждень і денний розклад належать попереднім даним, тому
   * очищаються: інакше після зміни групи чи ролі можна побачити чужий
   * розклад.</p>
   */
  private void applyUserData(UserData entered) {
    if (entered == null) {
      toast(getString(R.string.msg_changes_cancelled));
      return;
    }

    data = entered;
    Storage.saveUserData(this, entered.toValues());

    // Нагадування попередніх даних більше не актуальні.
    ReminderReceiver.scheduleReminders(this, null, LocalDate.now());

    week = null;
    Storage.saveScheduleFW(this, null);
    Storage.saveScheduleFD(this, null);

    draving();
    toast("Дані збережено");
    refreshWeek(false);
  }

  // ------------------------------------------------------------------
  // Дії кнопок
  // ------------------------------------------------------------------

  private void showDay() {
    if (week == null) {
      toast("Спочатку оновіть розклад");
      return;
    }
    startActivity(new Intent(this, ScheduleActivity.class)
        .putExtra(ScheduleActivity.EXTRA_MODE, ScheduleActivity.MODE_DAY)
        .putExtra(ScheduleActivity.EXTRA_DATE, LocalDate.now().toString()));
  }

  private void showWeek() {
    if (week == null) {
      toast("Спочатку оновіть розклад");
      return;
    }
    startActivity(new Intent(this, ScheduleActivity.class)
        .putExtra(ScheduleActivity.EXTRA_MODE, ScheduleActivity.MODE_CALENDAR));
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
            applyUserData(entered);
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
      draving();
    }

    new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          final List<Schedule> fetched = new RetrieveSchedule().retrieve(requestData);
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              if (requestData != data) {
                // Дані змінилися, поки тривав запит — результат уже неактуальний.
                loading = false;
                updateButton.setEnabled(true);
                refreshWeek(true);
                return;
              }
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
              if (requestData != data) {
                refreshWeek(true);
                return;
              }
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
