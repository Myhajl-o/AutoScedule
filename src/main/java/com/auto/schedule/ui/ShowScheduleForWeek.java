package com.auto.schedule.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.auto.schedule.R;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.LessonStatus;
import com.auto.schedule.model.Schedule;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Показує весь тижневий розклад у повноекранному діалозі.
 *
 * <p>Заняття з усіх днів збираються в один список, сортуються за часом і
 * розділяються заголовками днів.</p>
 */
public class ShowScheduleForWeek implements ShowSchedule {

  /** Дата і день тижня в заголовку дня, наприклад «05.12.2026, субота». */
  private static final DateTimeFormatter DAY_FORMAT =
      DateTimeFormatter.ofPattern("dd.MM.yyyy, EEEE", new Locale("uk", "UA"));

  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("HH:mm");

  private static final DateTimeFormatter STAMP_FORMAT =
      DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

  private static final Comparator<Lesson> BY_START = new Comparator<Lesson>() {
    @Override
    public int compare(Lesson first, Lesson second) {
      if (first.startsAt == null && second.startsAt == null) {
        return 0;
      }
      if (first.startsAt == null) {
        return 1;
      }
      if (second.startsAt == null) {
        return -1;
      }
      return first.startsAt.compareTo(second.startsAt);
    }
  };

  protected final Activity activity;

  public ShowScheduleForWeek(Activity activity) {
    this.activity = activity;
  }

  @Override
  public void show(List<Schedule> schedule) {
    if (schedule == null) {
      return;
    }

    View content = activity.getLayoutInflater().inflate(R.layout.dialog_schedule, null);
    TextView updated = content.findViewById(R.id.schedule_updated);
    LinearLayout container = content.findViewById(R.id.schedule_container);

    List<Lesson> lessons = collectLessons(schedule);
    updated.setText(subtitle(schedule, lessons.size()));

    if (lessons.isEmpty()) {
      TextView empty = new TextView(activity);
      int side = Math.round(16 * activity.getResources().getDisplayMetrics().density);
      empty.setPadding(side, 0, side, 0);
      empty.setText(R.string.msg_no_lessons);
      empty.setTextColor(activity.getColor(R.color.text_dim_on_light));
      empty.setTypeface(updated.getTypeface());
      empty.setTextSize(16f);
      container.addView(empty);
    } else {
      // Статуси фіксуються на момент відкриття розкладу.
      ZonedDateTime now = ZonedDateTime.now();
      LocalDate currentDay = null;
      for (Lesson lesson : lessons) {
        LocalDate day = lesson.startsAt == null ? null : lesson.startsAt.toLocalDate();
        if (day != null && !day.equals(currentDay)) {
          currentDay = day;
          container.addView(dayHeader(container, day));
        }
        container.addView(lessonRow(container, lesson, now));
      }
    }

    AlertDialog dialog = new AlertDialog.Builder(activity, R.style.AutoSchedule_DialogTheme)
        .setTitle(R.string.dialog_schedule_title)
        .setView(content)
        .setNegativeButton(R.string.action_close, null)
        .create();

    dialog.show();

    Window window = dialog.getWindow();
    if (window != null) {
      DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
      window.setLayout((int) (metrics.widthPixels * 0.94f),
          (int) (metrics.heightPixels * 0.86f));
    }
  }

  // ------------------------------------------------------------------
  // Внутрішнє
  // ------------------------------------------------------------------

  private List<Lesson> collectLessons(List<Schedule> week) {
    List<Lesson> lessons = new ArrayList<>();
    for (Schedule day : week) {
      if (day != null && day.sched != null) {
        lessons.addAll(day.sched);
      }
    }
    Collections.sort(lessons, BY_START);
    return lessons;
  }

  private TextView dayHeader(LinearLayout parent, LocalDate day) {
    TextView header = (TextView) activity.getLayoutInflater()
        .inflate(R.layout.item_day_header, parent, false);
    header.setText(DAY_FORMAT.format(day));

    // Перший день починається одразу під підписом, без зайвого відступу.
    if (parent.getChildCount() == 0) {
      LinearLayout.LayoutParams params =
          (LinearLayout.LayoutParams) header.getLayoutParams();
      params.topMargin = 0;
      header.setLayoutParams(params);
    }
    return header;
  }

  private View lessonRow(LinearLayout parent, Lesson lesson, ZonedDateTime now) {
    View row = activity.getLayoutInflater().inflate(R.layout.item_lesson, parent, false);

    TextView time = row.findViewById(R.id.lesson_time);
    ImageView statusIcon = row.findViewById(R.id.lesson_status_icon);
    TextView statusText = row.findViewById(R.id.lesson_status);
    TextView subject = row.findViewById(R.id.lesson_subject);
    TextView teacher = row.findViewById(R.id.lesson_teacher);
    TextView group = row.findViewById(R.id.lesson_group);

    time.setText(timeRange(lesson.startsAt, lesson.endsAt));
    applyStatus(time, statusIcon, statusText, lesson, now);
    subject.setText(lesson.subject == null ? "" : lesson.subject);

    if (lesson.teacher == null || lesson.teacher.trim().isEmpty()) {
      teacher.setVisibility(View.GONE);
    } else {
      teacher.setText(lesson.teacher);
    }

    // Група або потік із {@code <span class="gr_name">} / {@code gr2_name}.
    // Для занять своєї групи сервер це поле не друкує, тому рядок ховається.
    if (lesson.group == null || lesson.group.trim().isEmpty()) {
      group.setVisibility(View.GONE);
    } else {
      group.setText(lesson.group.trim());
    }
    return row;
  }

  /**
   * Фарбує час і додає праворуч іконку годинника з підписом стану пари.
   *
   * <p>Колір однаковий для часу, іконки та підпису: сірий — пара минула,
   * жовтий — триває, зелений — ще не почалася.</p>
   */
  private void applyStatus(TextView time, ImageView icon, TextView label,
      Lesson lesson, ZonedDateTime now) {
    LessonStatus status = LessonStatus.of(lesson.startsAt, lesson.endsAt, now);
    if (status == null) {
      icon.setVisibility(View.GONE);
      label.setVisibility(View.GONE);
      return;
    }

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

    int color = activity.getColor(colorRes);
    time.setTextColor(color);
    icon.setColorFilter(color);
    icon.setVisibility(View.VISIBLE);
    label.setText(textRes);
    label.setTextColor(color);
    label.setVisibility(View.VISIBLE);
  }

  private String timeRange(ZonedDateTime startsAt, ZonedDateTime endsAt) {
    String start = startsAt == null ? "--:--" : TIME_FORMAT.format(startsAt);
    String end = endsAt == null ? "--:--" : TIME_FORMAT.format(endsAt);
    return start + " - " + end;
  }

  private String subtitle(List<Schedule> week, int count) {
    int days = 0;
    ZonedDateTime updatedAt = null;
    for (Schedule day : week) {
      if (day == null) {
        continue;
      }
      if (day.sched != null && !day.sched.isEmpty()) {
        days++;
      }
      if (updatedAt == null) {
        updatedAt = day.updateTime;
      }
    }

    String summary = days + " " + (days == 1 ? "day" : "days")
        + " | " + count + " " + (count == 1 ? "lesson" : "lessons");
    if (updatedAt == null) {
      return summary;
    }
    return summary + " | updated " + STAMP_FORMAT.format(updatedAt);
  }
}
