package com.auto.schedule;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.auto.schedule.data.CreateSchedule;
import com.auto.schedule.data.RetrieveSchedule;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.LessonStatus;
import com.auto.schedule.model.Schedule;
import com.auto.schedule.model.UserData;
import com.auto.schedule.model.UserRole;
import com.auto.schedule.reminder.ReminderReceiver;
import com.auto.schedule.ui.CalendarModel;
import com.auto.schedule.ui.InputTeacherData;
import com.auto.schedule.ui.InputUserData;
import com.auto.schedule.ui.Registration;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Головний екран застосунку з нижньою навігацією.
 *
 * <p>Екран складається з трьох вкладок: «Розклад» (день), «Календар»
 * (два місяці) і «Профіль» (дані користувача та дії). Під час запуску
 * одразу відкривається «Розклад» на сьогодні — окремого меню немає.
 * Вкладки не перестворюються, а лише перемикають видимість, тому стан
 * (зокрема логотип у шапці дня) зберігається між переходами.</p>
 *
 * <p>Інтерфейс працює з тижневим розкладом ({@code List<Schedule>}), а
 * нагадування — лише з денним ({@code Schedule}). Після кожного оновлення
 * тиждень зберігається для UI, а потрібний день — окремо для нагадувань.</p>
 */
public class MainActivity extends Activity {

  private static final DateTimeFormatter STAMP_FORMAT =
      DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

  private static final Locale UKRAINIAN = new Locale("uk", "UA");

  private static final DateTimeFormatter WEEKDAY_FORMAT =
      DateTimeFormatter.ofPattern("EEEE", UKRAINIAN);

  private static final DateTimeFormatter DAY_NUMBER_FORMAT =
      DateTimeFormatter.ofPattern("dd");

  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("HH:mm");

  private static final DateTimeFormatter MONTH_FORMAT =
      DateTimeFormatter.ofPattern("LLLL", UKRAINIAN);

  /** Часи, які показуються завжди, навіть якщо пари немає. */
  private static final LocalTime[] FIXED_TIMES = {
      LocalTime.of(8, 0),
      LocalTime.of(9, 30),
      LocalTime.of(11, 0),
      LocalTime.of(12, 50),
      LocalTime.of(14, 20)
  };

  /** Скорочені дні тижня, понеділок перший. */
  private static final String[] WEEKDAYS = {
      "пн", "вт", "ср", "чт", "пт", "сб", "нд"
  };

  /** Код запиту дозволу на повідомлення (Android 13+). */
  private static final int REQUEST_NOTIFICATIONS = 1;

  /** Пауза перед польотом логотипа з центру в шапку. */
  private static final long SPLASH_HOLD_MS = 600L;

  /** Тривалість польоту логотипа. */
  private static final long SPLASH_FLIGHT_MS = 550L;

  /** Тривалість зникнення шару стартового екрана. */
  private static final long SPLASH_FADE_MS = 200L;

  /** Логотип у шапці дня менший за стартовий, тому під час польоту зменшується. */
  private static final float SPLASH_LOGO_SCALE = 0.8f;

  /** Мінімальна довжина горизонтального свайпу для зміни дня. */
  private static final float SWIPE_MIN_DP = 60f;

  private static final String STATE_TAB = "tab";
  private static final String STATE_DATE = "date";

  /** Вкладки нижньої навігації. */
  private enum Tab {
    DAY,
    CALENDAR,
    PROFILE
  }

  /** Дані користувача, для якого завантажується розклад. */
  private UserData data;

  /** Останній завантажений тижневий розклад. */
  private List<Schedule> week;

  /** Текст, який показується на вкладці профілю. */
  private String statusText = "";

  /** Логотип у шапці дня, куди прилітає логотип зі стартового екрана. */
  private View headerLogo;

  /** Шар стартового екрана та логотип, що летить. */
  private View splashOverlay;
  private View splashLogo;

  private View tabDay;
  private View tabCalendar;
  private View tabProfile;

  private View screenDay;
  private View screenCalendar;
  private View screenProfile;

  private LinearLayout dayContainer;
  private LinearLayout calendarContainer;
  private ScrollView dayScroll;
  private TextView dayWeekday;
  private TextView dayNumber;
  private TextView profileInfo;
  private Button updateButton;

  /** Активна вкладка, день на вкладці «Розклад» і стан завантаження. */
  private Tab tab = Tab.DAY;
  private LocalDate dayDate = LocalDate.now();
  private boolean loading;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);

    headerLogo = findViewById(R.id.header_logo);
    splashOverlay = findViewById(R.id.splash_overlay);
    splashLogo = findViewById(R.id.splash_logo);

    tabDay = findViewById(R.id.tab_day);
    tabCalendar = findViewById(R.id.tab_calendar);
    tabProfile = findViewById(R.id.tab_profile);

    tintTabIcons();

    screenDay = findViewById(R.id.screen_day);
    screenCalendar = findViewById(R.id.screen_calendar);
    screenProfile = findViewById(R.id.screen_profile);

    dayScroll = findViewById(R.id.day_scroll);
    dayContainer = findViewById(R.id.day_container);
    dayWeekday = findViewById(R.id.day_weekday);
    dayNumber = findViewById(R.id.day_number);
    calendarContainer = findViewById(R.id.calendar_container);
    profileInfo = findViewById(R.id.profile_info);
    updateButton = findViewById(R.id.btn_update_schedule);

    if (savedInstanceState != null) {
      tab = parseTab(savedInstanceState.getString(STATE_TAB));
      dayDate = readDate(savedInstanceState.getString(STATE_DATE));
    }

    tabDay.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        dayDate = LocalDate.now();
        showTab(Tab.DAY);
        scrollDayToTop();
      }
    });

    tabCalendar.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        showTab(Tab.CALENDAR);
      }
    });

    tabProfile.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        showTab(Tab.PROFILE);
      }
    });

    updateButton.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        updateSchedule();
      }
    });

    findViewById(R.id.btn_change_status).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        changeStatus();
      }
    });

    findViewById(R.id.btn_change_data).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        changeData();
      }
    });

    setupDaySwipe();

    loader();
    draving();
    showTab(tab);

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
      renderTab();
      refreshWeek(true);
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putString(STATE_TAB, tab.name());
    outState.putString(STATE_DATE, dayDate.toString());
  }

  @Override
  public void onBackPressed() {
    // З календаря та профілю «назад» повертає на сьогоднішній розклад.
    if (tab != Tab.DAY) {
      dayDate = LocalDate.now();
      showTab(Tab.DAY);
      scrollDayToTop();
      return;
    }
    super.onBackPressed();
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
        .scaleX(SPLASH_LOGO_SCALE)
        .scaleY(SPLASH_LOGO_SCALE)
        .setDuration(SPLASH_FLIGHT_MS)
        .setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f))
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

  /** Оновлює текст, який показується на вкладці профілю. */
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
  // Вкладки
  // ------------------------------------------------------------------

  /** Іконки вкладок фарбуються тим самим селектором, що й підписи. */
  private void tintTabIcons() {
    ColorStateList tint = getColorStateList(R.color.tab_text);
    ((ImageView) findViewById(R.id.tab_day_icon)).setImageTintList(tint);
    ((ImageView) findViewById(R.id.tab_calendar_icon)).setImageTintList(tint);
    ((ImageView) findViewById(R.id.tab_profile_icon)).setImageTintList(tint);
  }

  /** Перемикає видимість екранів і підсвічує активну вкладку. */
  private void showTab(Tab target) {
    tab = target;

    screenDay.setVisibility(target == Tab.DAY ? View.VISIBLE : View.GONE);
    screenCalendar.setVisibility(target == Tab.CALENDAR ? View.VISIBLE : View.GONE);
    screenProfile.setVisibility(target == Tab.PROFILE ? View.VISIBLE : View.GONE);

    tabDay.setSelected(target == Tab.DAY);
    tabCalendar.setSelected(target == Tab.CALENDAR);
    tabProfile.setSelected(target == Tab.PROFILE);

    renderTab();
  }

  /** Малює вміст активної вкладки. */
  private void renderTab() {
    switch (tab) {
      case CALENDAR:
        renderCalendar();
        break;
      case PROFILE:
        renderProfile();
        break;
      default:
        renderDay();
        break;
    }
  }

  private void renderDay() {
    dayWeekday.setText(capitalize(WEEKDAY_FORMAT.format(dayDate)));
    dayNumber.setText(DAY_NUMBER_FORMAT.format(dayDate));

    dayContainer.removeAllViews();
    if (week == null) {
      showEmptyState(dayContainer);
      return;
    }

    List<Lesson> lessons = CreateSchedule.selectDay(week, dayDate).sched;
    Map<LocalTime, List<Lesson>> byStart = groupByStart(lessons);

    // Статуси фіксуються на момент малювання екрана.
    ZonedDateTime now = ZonedDateTime.now();
    for (LocalTime time : slotTimes(lessons)) {
      dayContainer.addView(slotRow(dayContainer, time, byStart.get(time), now));
    }
  }

  private void renderCalendar() {
    calendarContainer.removeAllViews();
    if (week == null) {
      showEmptyState(calendarContainer);
      return;
    }

    LocalDate today = LocalDate.now();
    Set<LocalDate> lessonDays = CalendarModel.lessonDays(week);
    YearMonth first = CalendarModel.firstMonth(week, today);

    addMonth(calendarContainer, first, lessonDays, today);
    addMonth(calendarContainer, first.plusMonths(1), lessonDays, today);
  }

  private void renderProfile() {
    draving();
    profileInfo.setText(statusText);
    updateButton.setEnabled(!loading);
  }

  /** Порожній стан: повідомлення та кнопка повторної спроби. */
  private void showEmptyState(LinearLayout container) {
    View empty = getLayoutInflater().inflate(R.layout.view_empty_schedule, container, false);
    TextView message = empty.findViewById(R.id.empty_message);

    if (data == null) {
      message.setText(R.string.user_data_missing);
    } else if (loading) {
      message.setText(R.string.schedule_loading);
    } else {
      message.setText(R.string.schedule_empty);
    }

    empty.findViewById(R.id.btn_retry).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        updateSchedule();
      }
    });
    container.addView(empty);
  }

  // ------------------------------------------------------------------
  // День
  // ------------------------------------------------------------------

  /**
   * Горизонтальний свайп по розкладу дня перемикає день у межах
   * завантаженого тижня. Вертикальний скрол обробляє сам ScrollView.
   */
  private void setupDaySwipe() {
    final GestureDetector detector = new GestureDetector(this,
        new GestureDetector.SimpleOnGestureListener() {
          @Override
          public boolean onDown(MotionEvent event) {
            return true;
          }

          @Override
          public boolean onFling(MotionEvent first, MotionEvent second,
              float velocityX, float velocityY) {
            if (first == null || second == null) {
              return false;
            }
            float dx = second.getX() - first.getX();
            float dy = second.getY() - first.getY();
            if (Math.abs(dx) < dp(SWIPE_MIN_DP) || Math.abs(dx) < Math.abs(dy) * 1.5f) {
              return false;
            }
            shiftDay(dx < 0 ? 1 : -1);
            return true;
          }
        });

    dayScroll.setOnTouchListener(new View.OnTouchListener() {
      @Override
      public boolean onTouch(View view, MotionEvent event) {
        detector.onTouchEvent(event);
        // Подію не споживаємо — інакше ScrollView не прокрутиться.
        return false;
      }
    });
  }

  /** Зсуває день на {@code delta} у межах дат завантаженого тижня. */
  private void shiftDay(int delta) {
    if (week == null) {
      toast(getString(R.string.schedule_empty));
      return;
    }

    LocalDate today = LocalDate.now();
    LocalDate first = today;
    LocalDate last = today;
    Set<LocalDate> lessonDays = CalendarModel.lessonDays(week);
    if (!lessonDays.isEmpty()) {
      first = Collections.min(lessonDays);
      last = Collections.max(lessonDays);
      // Сьогодні теж лишається досяжним, навіть якщо пар у цей день немає.
      if (today.isBefore(first)) {
        first = today;
      }
      if (today.isAfter(last)) {
        last = today;
      }
    }

    LocalDate next = dayDate.plusDays(delta);
    if (next.isBefore(first) || next.isAfter(last)) {
      return;
    }

    dayDate = next;
    renderDay();
    scrollDayToTop();
  }

  private void scrollDayToTop() {
    dayScroll.scrollTo(0, 0);
  }

  /**
   * Часи рядків: п'ять обов'язкових плюс будь-які інші початки пар,
   * наприклад шоста пара після 14:20.
   */
  private List<LocalTime> slotTimes(List<Lesson> lessons) {
    TreeSet<LocalTime> times = new TreeSet<>();
    for (LocalTime time : FIXED_TIMES) {
      times.add(time);
    }
    if (lessons != null) {
      for (Lesson lesson : lessons) {
        if (lesson != null && lesson.startsAt != null) {
          times.add(minuteOf(lesson.startsAt.toLocalTime()));
        }
      }
    }
    return new ArrayList<>(times);
  }

  /** Групує пари з однаковим часом початку, зберігаючи порядок. */
  private Map<LocalTime, List<Lesson>> groupByStart(List<Lesson> lessons) {
    Map<LocalTime, List<Lesson>> slots = new LinkedHashMap<>();
    if (lessons == null) {
      return slots;
    }
    for (Lesson lesson : lessons) {
      if (lesson == null || lesson.startsAt == null) {
        continue;
      }
      LocalTime time = minuteOf(lesson.startsAt.toLocalTime());
      List<Lesson> slot = slots.get(time);
      if (slot == null) {
        slot = new ArrayList<>();
        slots.put(time, slot);
      }
      slot.add(lesson);
    }
    return slots;
  }

  private View slotRow(LinearLayout parent, LocalTime startsAt,
      List<Lesson> lessons, ZonedDateTime now) {
    View row = getLayoutInflater().inflate(R.layout.item_timeline_row, parent, false);

    TextView time = row.findViewById(R.id.slot_time);
    time.setText(TIME_FORMAT.format(startsAt));

    LinearLayout cards = row.findViewById(R.id.slot_cards);
    // Порожній слот лишається порожнім — картку не створюємо.
    if (lessons != null) {
      for (Lesson lesson : lessons) {
        cards.addView(lessonCard(cards, lesson, now));
      }
    }
    return row;
  }

  private static LocalTime minuteOf(LocalTime time) {
    return time.withSecond(0).withNano(0);
  }

  private View lessonCard(LinearLayout parent, Lesson lesson, ZonedDateTime now) {
    View card = getLayoutInflater().inflate(R.layout.item_lesson_card, parent, false);

    TextView subject = card.findViewById(R.id.lesson_subject);
    TextView teacher = card.findViewById(R.id.lesson_teacher);
    TextView group = card.findViewById(R.id.lesson_group);
    LinearLayout statusRow = card.findViewById(R.id.lesson_status_row);
    ImageView statusIcon = card.findViewById(R.id.lesson_status_icon);
    TextView statusText = card.findViewById(R.id.lesson_status);

    subject.setText(lesson.subject == null ? "" : lesson.subject);

    if (lesson.teacher == null || lesson.teacher.trim().isEmpty()) {
      teacher.setVisibility(View.GONE);
    } else {
      teacher.setText(lesson.teacher);
    }

    if (lesson.group == null || lesson.group.trim().isEmpty()) {
      group.setVisibility(View.GONE);
    } else {
      group.setText(lesson.group.trim());
    }

    LessonStatus status = LessonStatus.of(lesson.startsAt, lesson.endsAt, now);
    if (status == null) {
      statusRow.setVisibility(View.GONE);
    } else {
      int colorRes;
      int textRes;
      switch (status) {
        case PAST:
          colorRes = R.color.status_past;
          textRes = R.string.status_past;
          break;
        case ONGOING:
          colorRes = R.color.status_ongoing;
          textRes = R.string.status_ongoing;
          break;
        default:
          colorRes = R.color.status_upcoming;
          textRes = R.string.status_upcoming;
          break;
      }

      int color = getColor(colorRes);
      statusIcon.setColorFilter(color);
      statusText.setText(textRes);
      statusText.setTextColor(color);
    }
    return card;
  }

  // ------------------------------------------------------------------
  // Календар
  // ------------------------------------------------------------------

  private void addMonth(LinearLayout container, YearMonth month,
      Set<LocalDate> lessonDays, LocalDate today) {
    TextView title = new TextView(this);
    title.setText(MONTH_FORMAT.format(month));
    title.setTextColor(getColor(R.color.text_on_button));
    title.setTextSize(24f);
    title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
    title.setPadding(0, dp(16), 0, dp(8));
    container.addView(title);

    container.addView(weekdayHeader());

    List<CalendarModel.Cell> cells = CalendarModel.month(month, lessonDays, today);
    for (int i = 0; i < cells.size(); i += 7) {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setLayoutParams(new LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT,
          LinearLayout.LayoutParams.WRAP_CONTENT));
      for (int column = 0; column < 7; column++) {
        row.addView(dayCell(cells.get(i + column)));
      }
      container.addView(row);
    }
  }

  private LinearLayout weekdayHeader() {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(0, 0, 0, dp(6));

    for (String weekday : WEEKDAYS) {
      TextView label = new TextView(this);
      label.setText(weekday);
      label.setTextColor(getColor(R.color.text_dim_on_light));
      label.setTextSize(12f);
      label.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
      label.setGravity(Gravity.CENTER);
      label.setLayoutParams(new LinearLayout.LayoutParams(
          0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
      row.addView(label);
    }
    return row;
  }

  private FrameLayout dayCell(CalendarModel.Cell cell) {
    FrameLayout container = new FrameLayout(this);
    container.setLayoutParams(new LinearLayout.LayoutParams(
        0, dp(48), 1f));

    if (cell.isEmpty()) {
      return container;
    }

    final LocalDate date = cell.date;
    final int daySize = getResources().getDimensionPixelSize(R.dimen.calendar_day_size);

    TextView day = new TextView(this);
    FrameLayout.LayoutParams params =
        new FrameLayout.LayoutParams(daySize, daySize, Gravity.CENTER);
    day.setLayoutParams(params);
    day.setGravity(Gravity.CENTER);
    day.setText(String.valueOf(date.getDayOfMonth()));
    day.setTextSize(14f);
    day.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);

    if (cell.today) {
      day.setBackgroundResource(R.drawable.bg_calendar_day_today);
      day.setTextColor(getColor(R.color.text_on_button));
    } else if (cell.hasLessons) {
      day.setBackgroundResource(R.drawable.bg_calendar_day_active);
      day.setTextColor(getColor(R.color.text_on_button));
    } else {
      day.setBackgroundResource(R.drawable.bg_calendar_day_inactive);
      day.setTextColor(getColor(R.color.calendar_inactive_text));
    }

    if (cell.hasLessons) {
      day.setOnClickListener(new View.OnClickListener() {
        @Override
        public void onClick(View view) {
          openDay(date);
        }
      });
    }

    container.addView(day);
    return container;
  }

  /** Відкриває вибраний у календарі день на вкладці «Розклад». */
  private void openDay(LocalDate date) {
    dayDate = date;
    showTab(Tab.DAY);
    scrollDayToTop();
  }

  // ------------------------------------------------------------------
  // Профіль користувача
  // ------------------------------------------------------------------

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
    dayDate = LocalDate.now();
    Storage.saveScheduleFW(this, null);
    Storage.saveScheduleFD(this, null);

    renderTab();
    toast("Дані збережено");
    refreshWeek(false);
  }

  // ------------------------------------------------------------------
  // Дії
  // ------------------------------------------------------------------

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
              renderTab();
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
      renderTab();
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
              renderTab();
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
              renderTab();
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

  private int dp(float value) {
    return Math.round(value * getResources().getDisplayMetrics().density);
  }

  /** Перша літера велика: {@code субота} → {@code Субота}. */
  private static String capitalize(String value) {
    if (value == null || value.isEmpty()) {
      return value;
    }
    return value.substring(0, 1).toUpperCase(UKRAINIAN) + value.substring(1);
  }

  private static Tab parseTab(String value) {
    if (value != null) {
      try {
        return Tab.valueOf(value);
      } catch (IllegalArgumentException ignored) {
        // невідоме значення — відкриваємо розклад
      }
    }
    return Tab.DAY;
  }

  private LocalDate readDate(String value) {
    if (value != null) {
      try {
        return LocalDate.parse(value);
      } catch (RuntimeException ignored) {
        // пошкоджене значення — показуємо сьогодні
      }
    }
    return LocalDate.now();
  }
}
