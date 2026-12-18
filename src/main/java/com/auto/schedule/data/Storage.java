package com.auto.schedule.data;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;
import com.auto.schedule.model.SchedulePeriod;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Локальне сховище застосунку.
 *
 * <p>
 * Дані користувача та налаштування інтерфейсу зберігаються у
 * {@link SharedPreferences}. Розклад винесено в SQLite
 * ({@code auto_schedule.db}): сирі JSON-рядки більше не тримаються в пам'яті
 * й не читаються цілком заради одного дня.
 * </p>
 *
 * <p>
 * У базі є три сховища:
 * </p>
 * <ul>
 *   <li>{@code schedule_days} — по одному рядку на календарний день;</li>
 *   <li>{@code schedule_meta} — час останнього оновлення розкладу;</li>
 *   <li>{@code schedule_reminder} — знімок одного дня для нагадувань.</li>
 * </ul>
 *
 * <p>
 * {@link Context} передається в кожен метод — саме тому клас не тримає
 * посилання на {@code Context} і не створює витоків пам'яті.
 * </p>
 */
public final class Storage {

  private static final String PREFS_NAME = "auto_schedule";

  private static final String KEY_USER_DATA = "userData";
  private static final String KEY_SCHEDULE_PERIOD = "schedulePeriod";
  private static final String KEY_CUSTOM_RANGE_START = "customRangeStart";
  private static final String KEY_CUSTOM_RANGE_END = "customRangeEnd";

  /** Старий ключ знімка дня; потрібен лише для міграції. */
  private static final String KEY_SCHEDULE_FD = "scheduleFD";

  /** Старий ключ усього завантаженого діапазону. */
  private static final String KEY_SCHEDULE_ALL_LEGACY = "scheduleAll";

  /** Старий ключ часу оновлення. */
  private static final String KEY_SCHEDULE_UPDATE_TIME_LEGACY = "scheduleUpdateTime";

  /** Старий ключ тижневого розкладу. */
  private static final String KEY_SCHEDULE_FW_LEGACY = "scheduleFW";

  /** Найстаріший ключ, коли розклад зберігався без поділу на день/тиждень. */
  private static final String KEY_LEGACY_SCHEDULE = "schedule";

  /** Ключ часу оновлення в таблиці {@code schedule_meta}. */
  private static final String META_UPDATE_TIME = "update_time";

  private Storage() {
    // утилітарний клас: лише статичні методи
  }

  // ------------------------------------------------------------------
  // Дані користувача: [роль, ...поля ролі]
  // ------------------------------------------------------------------

  /**
   * Зберігає дані користувача.
   *
   * @param data список {@code [роль, ...поля ролі]}; {@code null} очищає
   *             запис
   */
  public static void saveUserData(Context context, List<String> data) {
    if (data == null) {
      prefs(context).edit().remove(KEY_USER_DATA).apply();
      return;
    }

    prefs(context).edit()
        .putString(KEY_USER_DATA, new JSONArray(data).toString())
        .apply();
  }

  /**
   * @return збережені дані користувача у вигляді списку рядків або
   *         {@code null}, якщо їх ще немає
   */
  public static List<String> loadUserData(Context context) {
    String raw = prefs(context).getString(KEY_USER_DATA, null);
    if (raw == null) {
      return null;
    }

    try {
      JSONArray json = new JSONArray(raw);
      if (json.length() == 0) {
        return null;
      }
      List<String> data = new ArrayList<>(json.length());
      for (int i = 0; i < json.length(); i++) {
        data.add(json.isNull(i) ? null : json.optString(i));
      }
      return data;
    } catch (JSONException | RuntimeException e) {
      // пошкоджений запис трактуємо як відсутній
      return null;
    }
  }

  // ------------------------------------------------------------------
  // Розклад на один день (для нагадувань)
  // ------------------------------------------------------------------

  /**
   * Зберігає знімок розкладу для нагадувань.
   *
   * @param schedule розклад за день; {@code null} очищає лише цей знімок
   */
  public static void saveScheduleFD(Context context, Schedule schedule) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);
      if (schedule == null) {
        db.delete(ScheduleDatabaseHelper.TABLE_REMINDER, null, null);
        return;
      }

      saveReminderRow(db, schedule);
    } finally {
      helper.close();
    }
  }

  /**
   * @return збережений знімок розкладу для нагадувань або {@code null},
   *         якщо його немає чи запис пошкоджений
   */
  public static Schedule loadScheduleFD(Context context) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);

      Cursor cursor = db.query(
          ScheduleDatabaseHelper.TABLE_REMINDER,
          new String[]{
              ScheduleDatabaseHelper.COLUMN_SCHEDULE_JSON,
              ScheduleDatabaseHelper.COLUMN_UPDATE_TIME
          },
          ScheduleDatabaseHelper.COLUMN_REMINDER_ID + " = 1",
          null, null, null, null, "1");
      try {
        if (!cursor.moveToFirst()) {
          return null;
        }
        String updateTime = cursor.isNull(1) ? null : cursor.getString(1);
        return parseSchedule(cursor.getString(0), updateTime);
      } finally {
        cursor.close();
      }
    } catch (RuntimeException e) {
      return null;
    } finally {
      helper.close();
    }
  }

  // ------------------------------------------------------------------
  // Розклад за днями
  // ------------------------------------------------------------------

  /**
   * Зберігає розклад за один календарний день.
   *
   * @param day      дата; {@code null} нічого не змінює
   * @param schedule розклад за день; {@code null} видаляє рядок цього дня
   */
  public static void saveScheduleDay(Context context, LocalDate day, Schedule schedule) {
    if (day == null) {
      return;
    }

    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      if (schedule == null) {
        db.delete(ScheduleDatabaseHelper.TABLE_DAYS,
            ScheduleDatabaseHelper.COLUMN_DAY + " = ?",
            new String[]{day.toString()});
        return;
      }

      saveDayRow(db, day, schedule);
      saveMetaUpdateTime(db, schedule.updateTime);
    } finally {
      helper.close();
    }
  }

  /**
   * Зберігає кілька днів однією транзакцією.
   *
   * @param days дні розкладу; {@code null} очищає всі дні. Значення
   *             {@code null} для окремого дня видаляє цей рядок
   */
  public static void saveScheduleDays(Context context, Map<LocalDate, Schedule> days) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();

      if (days == null) {
        db.beginTransaction();
        try {
          clearScheduleDays(db);
          db.setTransactionSuccessful();
        } finally {
          db.endTransaction();
        }
        removeLegacyDayPrefs(context);
        return;
      }

      db.beginTransaction();
      try {
        ZonedDateTime latest = null;
        for (Map.Entry<LocalDate, Schedule> entry : days.entrySet()) {
          LocalDate day = entry.getKey();
          if (day == null) {
            continue;
          }

          Schedule schedule = entry.getValue();
          if (schedule == null) {
            db.delete(ScheduleDatabaseHelper.TABLE_DAYS,
                ScheduleDatabaseHelper.COLUMN_DAY + " = ?",
                new String[]{day.toString()});
            continue;
          }

          saveDayRow(db, day, schedule);
          if (schedule.updateTime != null
              && (latest == null || schedule.updateTime.isAfter(latest))) {
            latest = schedule.updateTime;
          }
        }

        if (latest != null) {
          saveMetaUpdateTime(db, latest);
        }
        db.setTransactionSuccessful();
      } finally {
        db.endTransaction();
      }
    } finally {
      helper.close();
    }
  }

  /**
   * @param day дата
   * @return розклад за день або {@code null}, якщо дня немає на диску.
   *         Порожній {@link Schedule} з {@code updateTime} означає
   *         закешований день без занять
   */
  public static Schedule loadScheduleDay(Context context, LocalDate day) {
    if (day == null) {
      return null;
    }

    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);
      return loadDayRow(db, day);
    } catch (RuntimeException e) {
      return null;
    } finally {
      helper.close();
    }
  }

  /**
   * Читає лише три потрібні рядки: попередній день, вказаний і наступний.
   *
   * @param day центральний день; {@code null} дає порожню мапу
   * @return {@link LinkedHashMap} у хронологічному порядку; дні, яких немає
   *         на диску, пропускаються
   */
  public static Map<LocalDate, Schedule> loadSchedule3Days(Context context, LocalDate day) {
    Map<LocalDate, Schedule> result = new LinkedHashMap<>();
    if (day == null) {
      return result;
    }

    LocalDate from;
    LocalDate to;
    try {
      from = day.minusDays(1);
      to = day.plusDays(1);
    } catch (RuntimeException e) {
      return result;
    }

    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);

      Map<LocalDate, Schedule> loaded = new LinkedHashMap<>();
      Cursor cursor = db.query(
          ScheduleDatabaseHelper.TABLE_DAYS,
          new String[]{
              ScheduleDatabaseHelper.COLUMN_DAY,
              ScheduleDatabaseHelper.COLUMN_SCHEDULE_JSON,
              ScheduleDatabaseHelper.COLUMN_UPDATE_TIME
          },
          ScheduleDatabaseHelper.COLUMN_DAY + " >= ? AND "
              + ScheduleDatabaseHelper.COLUMN_DAY + " <= ?",
          new String[]{from.toString(), to.toString()},
          null, null, ScheduleDatabaseHelper.COLUMN_DAY + " ASC");
      try {
        while (cursor.moveToNext()) {
          LocalDate rowDay = parseDate(cursor.getString(0));
          if (rowDay == null) {
            continue;
          }
          String updateTime = cursor.isNull(2) ? null : cursor.getString(2);
          Schedule schedule = parseSchedule(cursor.getString(1), updateTime);
          if (schedule != null) {
            loaded.put(rowDay, schedule);
          }
        }
      } finally {
        cursor.close();
      }

      LocalDate current = from;
      while (true) {
        Schedule schedule = loaded.get(current);
        if (schedule != null) {
          result.put(current, schedule);
        }
        if (current.equals(to)) {
          break;
        }
        current = current.plusDays(1);
      }
      return result;
    } catch (RuntimeException e) {
      return result;
    } finally {
      helper.close();
    }
  }

  /**
   * Зберігає повний тиждень, отриманий із сервера, по одному рядку на день.
   *
   * <p>
   * Діапазон визначається за найранішою та найпізнішою датою занять, причому
   * сьогоднішній день завжди входить до нього. Дні без занять усередині
   * діапазону зберігаються як порожні закешовані дні, щоб не запитувати їх
   * повторно.
   * </p>
   *
   * @param week дні тижня; {@code null} очищає дні розкладу (знімок для
   *             нагадувань не чіпається)
   */
  public static void saveScheduleWeek(Context context, List<Schedule> week) {
    saveScheduleWeek(context, week, null);
  }

  /**
   * Зберігає завантажений розклад у межах явно вказаного діапазону.
   *
   * <p>
   * Використовується режимами календаря, коли інтерфейс має дозволяти
   * гортання в межах усього вибраного періоду, навіть якщо на його краях
   * немає занять. Кожен день діапазону зберігається окремим рядком;
   * зайняття для дня вибираються з {@code week}.
   * </p>
   *
   * @param week  завантажені дні; {@code null} очищає дні розкладу
   * @param range явний діапазон для збереження; {@code null} означає
   *              автоматичний діапазон за заняттями й сьогодні
   */
  public static void saveScheduleWeek(Context context, List<Schedule> week,
      ScheduleRange range) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();

      if (week == null) {
        db.beginTransaction();
        try {
          clearScheduleDays(db);
          db.setTransactionSuccessful();
        } finally {
          db.endTransaction();
        }
        removeLegacyDayPrefs(context);
        return;
      }

      LocalDate first;
      LocalDate last;
      ZonedDateTime latest = null;

      for (Schedule schedule : week) {
        if (schedule == null) {
          continue;
        }
        if (schedule.updateTime != null
            && (latest == null || schedule.updateTime.isAfter(latest))) {
          latest = schedule.updateTime;
        }
      }

      if (range != null) {
        first = range.start;
        last = range.end;
      } else {
        LocalDate today = LocalDate.now(Constants.UNIVERSITY_ZONE);
        first = today;
        last = today;
        for (Schedule schedule : week) {
          if (schedule == null || schedule.sched == null) {
            continue;
          }
          for (Lesson lesson : schedule.sched) {
            if (lesson == null || lesson.startsAt == null) {
              continue;
            }
            LocalDate lessonDay = lesson.startsAt.toLocalDate();
            if (lessonDay.isBefore(first)) {
              first = lessonDay;
            }
            if (lessonDay.isAfter(last)) {
              last = lessonDay;
            }
          }
        }
      }

      db.beginTransaction();
      try {
        clearScheduleDays(db);

        LocalDate current = first;
        while (true) {
          Schedule selected = CreateSchedule.selectDay(week, current);
          saveDayRow(db, current, selected);
          if (latest == null && selected.updateTime != null) {
            latest = selected.updateTime;
          }
          if (current.equals(last)) {
            break;
          }
          current = current.plusDays(1);
        }

        saveMetaUpdateTime(db, latest);
        db.setTransactionSuccessful();
      } finally {
        db.endTransaction();
      }
      removeLegacyDayPrefs(context);
    } finally {
      helper.close();
    }
  }

  /**
   * Легкий запит для календаря: лише дати, у яких є заняття.
   *
   * @return дати з {@code lesson_count > 0} у хронологічному порядку
   */
  public static Set<LocalDate> loadLessonDays(Context context) {
    Set<LocalDate> days = new LinkedHashSet<>();
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);

      Cursor cursor = db.query(
          ScheduleDatabaseHelper.TABLE_DAYS,
          new String[]{ScheduleDatabaseHelper.COLUMN_DAY},
          ScheduleDatabaseHelper.COLUMN_LESSON_COUNT + " > 0",
          null, null, null, ScheduleDatabaseHelper.COLUMN_DAY + " ASC");
      try {
        while (cursor.moveToNext()) {
          LocalDate day = parseDate(cursor.getString(0));
          if (day != null) {
            days.add(day);
          }
        }
      } finally {
        cursor.close();
      }
      return days;
    } catch (RuntimeException e) {
      return days;
    } finally {
      helper.close();
    }
  }

  /**
   * @return кількість днів, у яких є хоча б одне заняття
   */
  public static int countScheduleDays(Context context) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);
      Cursor cursor = db.rawQuery(
          "SELECT COUNT(*) FROM " + ScheduleDatabaseHelper.TABLE_DAYS
              + " WHERE " + ScheduleDatabaseHelper.COLUMN_LESSON_COUNT + " > 0",
          null);
      try {
        return cursor.moveToFirst() ? cursor.getInt(0) : 0;
      } finally {
        cursor.close();
      }
    } catch (RuntimeException e) {
      return 0;
    } finally {
      helper.close();
    }
  }

  /**
   * @return сумарна кількість занять у збережених днях
   */
  public static int countLessons(Context context) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);
      Cursor cursor = db.rawQuery(
          "SELECT COALESCE(SUM(" + ScheduleDatabaseHelper.COLUMN_LESSON_COUNT
              + "), 0) FROM " + ScheduleDatabaseHelper.TABLE_DAYS,
          null);
      try {
        return cursor.moveToFirst() ? cursor.getInt(0) : 0;
      } finally {
        cursor.close();
      }
    } catch (RuntimeException e) {
      return 0;
    } finally {
      helper.close();
    }
  }

  /**
   * @return час останнього оновлення розкладу або {@code null}
   */
  public static ZonedDateTime loadScheduleUpdateTime(Context context) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      migrateLegacy(context, db);

      ZonedDateTime time = loadMetaUpdateTime(db);
      if (time == null) {
        time = loadFallbackUpdateTime(db);
        if (time != null) {
          saveMetaUpdateTime(db, time);
        }
      }
      return time;
    } catch (RuntimeException e) {
      return null;
    } finally {
      helper.close();
    }
  }

  /**
   * Видаляє весь збережений розклад: дні, знімок для нагадувань, час
   * оновлення та старі ключі {@link SharedPreferences}.
   */
  public static void clearSchedule(Context context) {
    ScheduleDatabaseHelper helper = new ScheduleDatabaseHelper(context);
    try {
      SQLiteDatabase db = helper.getWritableDatabase();
      db.beginTransaction();
      try {
        db.delete(ScheduleDatabaseHelper.TABLE_DAYS, null, null);
        db.delete(ScheduleDatabaseHelper.TABLE_REMINDER, null, null);
        db.delete(ScheduleDatabaseHelper.TABLE_META, null, null);
        db.setTransactionSuccessful();
      } finally {
        db.endTransaction();
      }
    } finally {
      helper.close();
    }

    prefs(context).edit()
        .remove(KEY_SCHEDULE_FD)
        .remove(KEY_SCHEDULE_ALL_LEGACY)
        .remove(KEY_SCHEDULE_UPDATE_TIME_LEGACY)
        .remove(KEY_SCHEDULE_FW_LEGACY)
        .remove(KEY_LEGACY_SCHEDULE)
        .apply();
  }

  // ------------------------------------------------------------------
  // Період календаря та власний діапазон
  // ------------------------------------------------------------------

  /**
   * Зберігає вибраний період календаря.
   *
   * @param period період; {@code null} скидає до тижня
   */
  public static void saveSchedulePeriod(Context context, SchedulePeriod period) {
    if (period == null) {
      prefs(context).edit().remove(KEY_SCHEDULE_PERIOD).apply();
      return;
    }
    prefs(context).edit()
        .putString(KEY_SCHEDULE_PERIOD, period.name())
        .apply();
  }

  /** @return збережений період календаря; типово {@link SchedulePeriod#WEEK} */
  public static SchedulePeriod loadSchedulePeriod(Context context) {
    return SchedulePeriod.fromName(
        prefs(context).getString(KEY_SCHEDULE_PERIOD, null));
  }

  /**
   * Зберігає власний діапазон дат для режиму «На вибір».
   *
   * @param range діапазон; {@code null} очищає запис
   */
  public static void saveCustomScheduleRange(Context context, ScheduleRange range) {
    if (range == null) {
      prefs(context).edit()
          .remove(KEY_CUSTOM_RANGE_START)
          .remove(KEY_CUSTOM_RANGE_END)
          .apply();
      return;
    }
    prefs(context).edit()
        .putString(KEY_CUSTOM_RANGE_START, range.start.toString())
        .putString(KEY_CUSTOM_RANGE_END, range.end.toString())
        .apply();
  }

  /**
   * @return збережений власний діапазон або {@code null}, якщо його немає
   *         чи запис пошкоджений
   */
  public static ScheduleRange loadCustomScheduleRange(Context context) {
    SharedPreferences shared = prefs(context);
    String start = shared.getString(KEY_CUSTOM_RANGE_START, null);
    String end = shared.getString(KEY_CUSTOM_RANGE_END, null);
    if (start == null || end == null) {
      return null;
    }
    try {
      return ScheduleRange.of(LocalDate.parse(start), LocalDate.parse(end));
    } catch (RuntimeException e) {
      return null;
    }
  }

  // ------------------------------------------------------------------
  // Внутрішнє: доступ до SharedPreferences
  // ------------------------------------------------------------------

  private static SharedPreferences prefs(Context context) {
    return context.getApplicationContext()
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }

  /**
   * Прибирає старі ключі днів, щоб після очищення розкладу міграція не
   * повернула його з SharedPreferences.
   */
  private static void removeLegacyDayPrefs(Context context) {
    prefs(context).edit()
        .remove(KEY_SCHEDULE_ALL_LEGACY)
        .remove(KEY_SCHEDULE_UPDATE_TIME_LEGACY)
        .remove(KEY_SCHEDULE_FW_LEGACY)
        .remove(KEY_LEGACY_SCHEDULE)
        .apply();
  }

  // ------------------------------------------------------------------
  // Внутрішнє: одноразова міграція зі SharedPreferences
  // ------------------------------------------------------------------

  /**
   * Переносить старі записи розкладу в SQLite й видаляє використані ключі.
   *
   * <p>
   * Міграція запускається ліниво перед першим читанням. Якщо в базі вже є
   * дані, відповідний старий ключ лише видаляється, щоб не перезаписати
   * новіший розклад. Пошкоджені JSON-записи пропускаються.
   * </p>
   */
  private static void migrateLegacy(Context context, SQLiteDatabase db) {
    SharedPreferences shared = prefs(context);
    String reminder = shared.getString(KEY_SCHEDULE_FD, null);
    String all = shared.getString(KEY_SCHEDULE_ALL_LEGACY, null);
    String week = shared.getString(KEY_SCHEDULE_FW_LEGACY, null);
    String legacy = shared.getString(KEY_LEGACY_SCHEDULE, null);
    String updateTime = shared.getString(KEY_SCHEDULE_UPDATE_TIME_LEGACY, null);

    if (reminder == null && all == null && week == null
        && legacy == null && updateTime == null) {
      return;
    }

    if (!hasReminder(db)) {
      if (reminder != null) {
        migrateReminder(db, reminder);
      } else if (legacy != null) {
        migrateReminder(db, legacy);
      }
    }

    if (!hasScheduleDays(db)) {
      if (all != null) {
        migrateDayArray(db, all);
      } else if (week != null) {
        migrateDayArray(db, week);
      } else if (legacy != null) {
        migrateDayObject(db, legacy);
      }
    }

    if (updateTime != null) {
      try {
        saveMetaUpdateTime(db, timeFromString(updateTime));
      } catch (RuntimeException e) {
        // пошкоджений час оновлення просто ігноруємо
      }
    }

    shared.edit()
        .remove(KEY_SCHEDULE_FD)
        .remove(KEY_SCHEDULE_ALL_LEGACY)
        .remove(KEY_SCHEDULE_UPDATE_TIME_LEGACY)
        .remove(KEY_SCHEDULE_FW_LEGACY)
        .remove(KEY_LEGACY_SCHEDULE)
        .apply();
  }

  private static void migrateReminder(SQLiteDatabase db, String raw) {
    Schedule schedule;
    try {
      schedule = scheduleFromJson(new JSONObject(raw));
    } catch (JSONException | RuntimeException e) {
      // пошкоджений запис не переносимо
      return;
    }

    saveReminderRow(db, schedule);
  }

  private static void migrateDayArray(SQLiteDatabase db, String raw) {
    List<Schedule> schedules = new ArrayList<>();
    try {
      JSONArray json = new JSONArray(raw);
      for (int i = 0; i < json.length(); i++) {
        JSONObject day = json.optJSONObject(i);
        if (day == null) {
          continue;
        }
        try {
          schedules.add(scheduleFromJson(day));
        } catch (RuntimeException e) {
          // пошкоджений день пропускаємо, решту переносимо
        }
      }
    } catch (JSONException | RuntimeException e) {
      // пошкоджений масив не переносимо
      return;
    }

    saveMigratedDays(db, schedules);
  }

  private static void migrateDayObject(SQLiteDatabase db, String raw) {
    Schedule schedule;
    try {
      schedule = scheduleFromJson(new JSONObject(raw));
    } catch (JSONException | RuntimeException e) {
      // пошкоджений запис не переносимо
      return;
    }

    List<Schedule> schedules = new ArrayList<>(1);
    schedules.add(schedule);
    saveMigratedDays(db, schedules);
  }

  /**
   * Групує заняття старих записів за датою. Порожні дні в межах діапазону
   * (включно із сьогодні) зберігаються як закешовані, щоб свайпи працювали
   * так само, як і до міграції. Старі записи без занять датувати неможливо,
   * тому вони пропускаються.
   */
  private static void saveMigratedDays(SQLiteDatabase db, List<Schedule> schedules) {
    Map<LocalDate, List<Lesson>> byDay = new TreeMap<>();
    ZonedDateTime updateTime = null;

    for (Schedule schedule : schedules) {
      if (schedule == null) {
        continue;
      }
      if (schedule.updateTime != null
          && (updateTime == null || schedule.updateTime.isAfter(updateTime))) {
        updateTime = schedule.updateTime;
      }
      if (schedule.sched == null) {
        continue;
      }
      for (Lesson lesson : schedule.sched) {
        if (lesson == null || lesson.startsAt == null) {
          continue;
        }
        LocalDate day = lesson.startsAt.toLocalDate();
        List<Lesson> lessons = byDay.get(day);
        if (lessons == null) {
          lessons = new ArrayList<>();
          byDay.put(day, lessons);
        }
        lessons.add(lesson);
      }
    }

    if (byDay.isEmpty()) {
      if (updateTime != null) {
        saveMetaUpdateTime(db, updateTime);
      }
      return;
    }

    LocalDate today = LocalDate.now(Constants.UNIVERSITY_ZONE);
    LocalDate first = today;
    LocalDate last = today;
    for (LocalDate day : byDay.keySet()) {
      if (day.isBefore(first)) {
        first = day;
      }
      if (day.isAfter(last)) {
        last = day;
      }
    }

    db.beginTransaction();
    try {
      LocalDate current = first;
      while (true) {
        List<Lesson> lessons = byDay.get(current);
        if (lessons == null) {
          lessons = new ArrayList<>();
        }
        saveDayRow(db, current, new Schedule(updateTime, lessons));
        if (current.equals(last)) {
          break;
        }
        current = current.plusDays(1);
      }
      saveMetaUpdateTime(db, updateTime);
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }

  // ------------------------------------------------------------------
  // Внутрішнє: рядки SQLite
  // ------------------------------------------------------------------

  private static Schedule loadDayRow(SQLiteDatabase db, LocalDate day) {
    Cursor cursor = db.query(
        ScheduleDatabaseHelper.TABLE_DAYS,
        new String[]{
            ScheduleDatabaseHelper.COLUMN_SCHEDULE_JSON,
            ScheduleDatabaseHelper.COLUMN_UPDATE_TIME
        },
        ScheduleDatabaseHelper.COLUMN_DAY + " = ?",
        new String[]{day.toString()}, null, null, null, "1");
    try {
      if (!cursor.moveToFirst()) {
        return null;
      }
      String updateTime = cursor.isNull(1) ? null : cursor.getString(1);
      return parseSchedule(cursor.getString(0), updateTime);
    } finally {
      cursor.close();
    }
  }

  private static void saveDayRow(SQLiteDatabase db, LocalDate day, Schedule schedule) {
    ContentValues values = new ContentValues();
    values.put(ScheduleDatabaseHelper.COLUMN_DAY, day.toString());
    values.put(ScheduleDatabaseHelper.COLUMN_SCHEDULE_JSON,
        scheduleToJson(schedule).toString());
    values.put(ScheduleDatabaseHelper.COLUMN_UPDATE_TIME,
        timeToString(schedule.updateTime));
    values.put(ScheduleDatabaseHelper.COLUMN_LESSON_COUNT, lessonCount(schedule));

    db.insertWithOnConflict(ScheduleDatabaseHelper.TABLE_DAYS, null, values,
        SQLiteDatabase.CONFLICT_REPLACE);
  }

  private static void saveReminderRow(SQLiteDatabase db, Schedule schedule) {
    ContentValues values = new ContentValues();
    values.put(ScheduleDatabaseHelper.COLUMN_REMINDER_ID, 1);
    values.put(ScheduleDatabaseHelper.COLUMN_SCHEDULE_JSON,
        scheduleToJson(schedule).toString());
    values.put(ScheduleDatabaseHelper.COLUMN_UPDATE_TIME,
        timeToString(schedule.updateTime));

    db.insertWithOnConflict(ScheduleDatabaseHelper.TABLE_REMINDER, null, values,
        SQLiteDatabase.CONFLICT_REPLACE);
  }

  private static void clearScheduleDays(SQLiteDatabase db) {
    db.delete(ScheduleDatabaseHelper.TABLE_DAYS, null, null);
    deleteMetaUpdateTime(db);
  }

  private static boolean hasScheduleDays(SQLiteDatabase db) {
    Cursor cursor = db.query(ScheduleDatabaseHelper.TABLE_DAYS,
        new String[]{ScheduleDatabaseHelper.COLUMN_DAY},
        null, null, null, null, null, "1");
    try {
      return cursor.moveToFirst();
    } finally {
      cursor.close();
    }
  }

  private static boolean hasReminder(SQLiteDatabase db) {
    Cursor cursor = db.query(ScheduleDatabaseHelper.TABLE_REMINDER,
        new String[]{ScheduleDatabaseHelper.COLUMN_REMINDER_ID},
        ScheduleDatabaseHelper.COLUMN_REMINDER_ID + " = 1",
        null, null, null, null, "1");
    try {
      return cursor.moveToFirst();
    } finally {
      cursor.close();
    }
  }

  private static int lessonCount(Schedule schedule) {
    if (schedule == null || schedule.sched == null) {
      return 0;
    }
    int count = 0;
    for (Lesson lesson : schedule.sched) {
      if (lesson != null) {
        count++;
      }
    }
    return count;
  }

  // ------------------------------------------------------------------
  // Внутрішнє: час оновлення в schedule_meta
  // ------------------------------------------------------------------

  private static void saveMetaUpdateTime(SQLiteDatabase db, ZonedDateTime time) {
    if (time == null) {
      return;
    }

    ContentValues values = new ContentValues();
    values.put(ScheduleDatabaseHelper.COLUMN_META_KEY, META_UPDATE_TIME);
    values.put(ScheduleDatabaseHelper.COLUMN_META_VALUE, timeToString(time));
    db.insertWithOnConflict(ScheduleDatabaseHelper.TABLE_META, null, values,
        SQLiteDatabase.CONFLICT_REPLACE);
  }

  private static void deleteMetaUpdateTime(SQLiteDatabase db) {
    db.delete(ScheduleDatabaseHelper.TABLE_META,
        ScheduleDatabaseHelper.COLUMN_META_KEY + " = ?",
        new String[]{META_UPDATE_TIME});
  }

  private static ZonedDateTime loadMetaUpdateTime(SQLiteDatabase db) {
    Cursor cursor = db.query(ScheduleDatabaseHelper.TABLE_META,
        new String[]{ScheduleDatabaseHelper.COLUMN_META_VALUE},
        ScheduleDatabaseHelper.COLUMN_META_KEY + " = ?",
        new String[]{META_UPDATE_TIME}, null, null, null, "1");
    try {
      if (!cursor.moveToFirst()) {
        return null;
      }
      return timeFromString(cursor.getString(0));
    } catch (RuntimeException e) {
      return null;
    } finally {
      cursor.close();
    }
  }

  private static ZonedDateTime loadFallbackUpdateTime(SQLiteDatabase db) {
    return latestRowUpdateTime(db,
        ScheduleDatabaseHelper.TABLE_DAYS, ScheduleDatabaseHelper.COLUMN_DAY);
  }

  private static ZonedDateTime latestRowUpdateTime(
      SQLiteDatabase db, String table, String orderColumn) {
    Cursor cursor = db.query(table,
        new String[]{ScheduleDatabaseHelper.COLUMN_UPDATE_TIME},
        ScheduleDatabaseHelper.COLUMN_UPDATE_TIME + " IS NOT NULL",
        null, null, null, orderColumn + " DESC", "1");
    try {
      if (!cursor.moveToFirst()) {
        return null;
      }
      return timeFromString(cursor.getString(0));
    } catch (RuntimeException e) {
      return null;
    } finally {
      cursor.close();
    }
  }

  // ------------------------------------------------------------------
  // Внутрішнє: розбір збережених рядків
  // ------------------------------------------------------------------

  private static Schedule parseSchedule(String raw, String fallbackUpdateTime) {
    if (raw == null) {
      return null;
    }

    try {
      Schedule schedule = scheduleFromJson(new JSONObject(raw));
      if (schedule.updateTime == null && fallbackUpdateTime != null) {
        schedule.updateTime = timeFromString(fallbackUpdateTime);
      }
      return schedule;
    } catch (JSONException | RuntimeException e) {
      return null;
    }
  }

  private static LocalDate parseDate(String value) {
    if (value == null || value.isEmpty()) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (RuntimeException e) {
      return null;
    }
  }

  // ------------------------------------------------------------------
  // Внутрішнє: Schedule <-> JSON
  // ------------------------------------------------------------------

  private static JSONObject scheduleToJson(Schedule schedule) {
    JSONObject json = new JSONObject();
    try {
      json.put("updateTime", timeToString(schedule.updateTime));

      JSONArray lessons = new JSONArray();
      if (schedule.sched != null) {
        for (Lesson lesson : schedule.sched) {
          lessons.put(lessonToJson(lesson));
        }
      }
      json.put("sched", lessons);
    } catch (JSONException e) {
      throw new IllegalStateException("Не вдалося серіалізувати Schedule", e);
    }
    return json;
  }

  private static Schedule scheduleFromJson(JSONObject json) {
    ZonedDateTime updateTime = timeFromString(
        json.isNull("updateTime") ? null : json.optString("updateTime"));

    JSONArray lessons = json.optJSONArray("sched");
    List<Lesson> sched = new ArrayList<>();
    if (lessons != null) {
      for (int i = 0; i < lessons.length(); i++) {
        JSONObject lesson = lessons.optJSONObject(i);
        if (lesson != null) {
          sched.add(lessonFromJson(lesson));
        }
      }
    }

    return new Schedule(updateTime, sched);
  }

  // ------------------------------------------------------------------
  // Внутрішнє: Lesson <-> JSON
  // ------------------------------------------------------------------

  private static JSONObject lessonToJson(Lesson lesson) {
    JSONObject json = new JSONObject();
    try {
      json.put("id", lesson.id);
      json.put("subject", lesson.subject);
      json.put("startsAt", timeToString(lesson.startsAt));
      json.put("endsAt", timeToString(lesson.endsAt));
      json.put("group", lesson.group);
      json.put("teacher", lesson.teacher);
    } catch (JSONException e) {
      throw new IllegalStateException("Не вдалося серіалізувати Lesson", e);
    }
    return json;
  }

  private static Lesson lessonFromJson(JSONObject json) {
    return new Lesson(
        json.isNull("id") ? null : json.optString("id"),
        json.isNull("subject") ? null : json.optString("subject"),
        timeFromString(json.isNull("startsAt") ? null : json.optString("startsAt")),
        timeFromString(json.isNull("endsAt") ? null : json.optString("endsAt")),
        json.isNull("group") ? null : json.optString("group"),
        json.isNull("teacher") ? null : json.optString("teacher"));
  }

  // ------------------------------------------------------------------
  // Внутрішнє: ZonedDateTime <-> ISO-8601
  // ------------------------------------------------------------------

  private static String timeToString(ZonedDateTime time) {
    return time == null ? null : time.toString();
  }

  private static ZonedDateTime timeFromString(String value) {
    if (value == null || value.trim().isEmpty()) {
      return null;
    }
    return ZonedDateTime.parse(value);
  }
}
