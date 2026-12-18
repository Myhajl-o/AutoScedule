package com.auto.schedule.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * SQLite-сховище розкладу.
 *
 * <p>
 * База містить три таблиці:
 * </p>
 * <ul>
 *   <li>{@code schedule_days} — по одному рядку на календарний день;</li>
 *   <li>{@code schedule_meta} — службові значення, зокрема час оновлення;</li>
 *   <li>{@code schedule_reminder} — один знімок розкладу для нагадувань.</li>
 * </ul>
 *
 * <p>
 * Дати зберігаються рядками {@link java.time.LocalDate#toString()} у форматі
 * {@code yyyy-MM-dd}. Сам розклад лежить у JSON-колонці, формат якої
 * збігається зі старими записами {@link Storage}, щоб міграція не втрачала
 * даних.
 * </p>
 */
final class ScheduleDatabaseHelper extends SQLiteOpenHelper {

  static final String DATABASE_NAME = "auto_schedule.db";

  private static final int DATABASE_VERSION = 1;

  static final String TABLE_DAYS = "schedule_days";
  static final String COLUMN_DAY = "day";
  static final String COLUMN_SCHEDULE_JSON = "schedule_json";
  static final String COLUMN_UPDATE_TIME = "update_time";
  static final String COLUMN_LESSON_COUNT = "lesson_count";

  static final String TABLE_META = "schedule_meta";
  static final String COLUMN_META_KEY = "meta_key";
  static final String COLUMN_META_VALUE = "meta_value";

  static final String TABLE_REMINDER = "schedule_reminder";
  static final String COLUMN_REMINDER_ID = "id";

  ScheduleDatabaseHelper(Context context) {
    super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
  }

  @Override
  public void onCreate(SQLiteDatabase db) {
    db.execSQL("CREATE TABLE " + TABLE_DAYS + " ("
        + COLUMN_DAY + " TEXT PRIMARY KEY, "
        + COLUMN_SCHEDULE_JSON + " TEXT NOT NULL, "
        + COLUMN_UPDATE_TIME + " TEXT, "
        + COLUMN_LESSON_COUNT + " INTEGER NOT NULL)");

    db.execSQL("CREATE TABLE " + TABLE_META + " ("
        + COLUMN_META_KEY + " TEXT PRIMARY KEY, "
        + COLUMN_META_VALUE + " TEXT)");

    db.execSQL("CREATE TABLE " + TABLE_REMINDER + " ("
        + COLUMN_REMINDER_ID + " INTEGER PRIMARY KEY CHECK ("
        + COLUMN_REMINDER_ID + " = 1), "
        + COLUMN_SCHEDULE_JSON + " TEXT NOT NULL, "
        + COLUMN_UPDATE_TIME + " TEXT)");
  }

  @Override
  public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    // Перша версія схеми; майбутні зміни додаються тут.
  }
}
