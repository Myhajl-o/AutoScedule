package com.auto.schedule.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.auto.schedule.R;
import com.auto.schedule.data.CreateSchedule;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.LessonStatus;
import com.auto.schedule.model.Schedule;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Повноекранний розклад: окремий день або календар двох місяців.
 *
 * <p>Денний режим малює вертикальну шкалу з часовими бульбашками, а
 * праворуч — картки пар. Календар показує два місяці; активними є лише дні,
 * для яких у завантаженому тижні є заняття.</p>
 */
public class ScheduleActivity extends Activity {

  public static final String EXTRA_MODE = "mode";
  public static final String EXTRA_DATE = "date";

  public static final String MODE_DAY = "day";
  public static final String MODE_CALENDAR = "calendar";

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

  private List<Schedule> week;

  /** Поточний режим екрана: день або календар. */
  private String mode;

  /** Дата для денного режиму. */
  private LocalDate date;

  /** Перший {@link #onResume()} іде одразу після {@link #onCreate()}. */
  private boolean firstResume = true;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    mode = getIntent().getStringExtra(EXTRA_MODE);
    date = readDate(getIntent().getStringExtra(EXTRA_DATE));
    week = Storage.loadScheduleFW(this);
    render();
  }

  @Override
  protected void onResume() {
    super.onResume();

    if (firstResume) {
      firstResume = false;
      return;
    }

    // Тиждень міг оновитися у фоні — перечитуємо сховище й перемальовуємо.
    week = Storage.loadScheduleFW(this);
    render();
  }

  private void render() {
    if (MODE_CALENDAR.equals(mode)) {
      showCalendar();
    } else {
      showDay(date);
    }
  }

  // ------------------------------------------------------------------
  // День
  // ------------------------------------------------------------------

  private void showDay(LocalDate date) {
    setContentView(R.layout.activity_schedule_day);

    TextView weekday = findViewById(R.id.day_weekday);
    weekday.setText(capitalize(WEEKDAY_FORMAT.format(date)));

    TextView number = findViewById(R.id.day_number);
    number.setText(DAY_NUMBER_FORMAT.format(date));

    findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        finish();
      }
    });

    LinearLayout container = findViewById(R.id.day_container);
    List<Lesson> lessons = CreateSchedule.selectDay(week, date).sched;
    Map<LocalTime, List<Lesson>> byStart = groupByStart(lessons);

    // Статуси фіксуються на момент відкриття екрана.
    ZonedDateTime now = ZonedDateTime.now();
    for (LocalTime time : slotTimes(lessons)) {
      container.addView(slotRow(container, time, byStart.get(time), now));
    }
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

  private void showCalendar() {
    setContentView(R.layout.activity_schedule_calendar);

    LinearLayout container = findViewById(R.id.calendar_container);
    LocalDate today = LocalDate.now();
    Set<LocalDate> lessonDays = CalendarModel.lessonDays(week);
    YearMonth first = CalendarModel.firstMonth(week, today);

    addMonth(container, first, lessonDays, today);
    addMonth(container, first.plusMonths(1), lessonDays, today);
  }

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

  private void openDay(LocalDate date) {
    startActivity(new Intent(this, ScheduleActivity.class)
        .putExtra(EXTRA_MODE, MODE_DAY)
        .putExtra(EXTRA_DATE, date.toString()));
  }

  // ------------------------------------------------------------------
  // Дрібне
  // ------------------------------------------------------------------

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
}
