package com.auto.schedule.reminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.data.CreateSchedule;
import com.auto.schedule.data.RetrieveSchedule;
import com.auto.schedule.data.ScheduleRange;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Message;
import com.auto.schedule.model.Schedule;
import com.auto.schedule.model.SchedulePeriod;
import com.auto.schedule.model.UserData;
import com.auto.schedule.settings.SettingsStore;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Планувальник нагадувань і оновлень розкладу.
 *
 * <p>Має два незалежні сценарії:</p>
 * <ul>
 *   <li><b>О 7:30</b> — щоденна перевірка. Розклад завантажується завжди,
 *       незалежно від того, чи він уже є у сховищі, і для кожної пари
 *       створюється нагадування за 10 хвилин до початку. Якщо мережа
 *       недоступна, використовується збережений розклад на сьогодні або
 *       перевірка повторюється пізніше.</li>
 *   <li><b>Після останньої пари</b> — тихе оновлення. Розклад
 *       перезавантажується на наступний день, щоб увечері було видно
 *       заняття на завтра, і одразу плануються нагадування на цей день.</li>
 * </ul>
 *
 * <p>Мережева робота виконується у {@link ReminderJobService}, а не в
 * {@link BroadcastReceiver}: бродкаст має обмежений час, а завантаження
 * розкладу може тривати довше.</p>
 *
 * <p>Якщо на сьогодні пар немає (вихідний), тихе оновлення виконується
 * о 16:00. Після перезавантаження пристрою, оновлення застосунку або
 * зміни часу будильники відновлюються.</p>
 */
public class ReminderReceiver extends BroadcastReceiver {

  private static final String TAG = "ReminderReceiver";

  /** Щоденна перевірка розкладу (7:30). */
  public static final String ACTION_DAILY_CHECK = "com.auto.schedule.action.DAILY_CHECK";

  /** Показ конкретного нагадування (надсилається AlarmManager-ом). */
  public static final String ACTION_SHOW_REMINDER = "com.auto.schedule.action.SHOW_REMINDER";

  /** Тиже оновлення розкладу на наступний день після занять. */
  public static final String ACTION_REFRESH_AFTER_LESSONS =
      "com.auto.schedule.action.REFRESH_AFTER_LESSONS";

  public static final String EXTRA_KEY = "key";
  public static final String EXTRA_MESSAGE = "message";
  public static final String EXTRA_TIME = "time";

  /** Останні показані нагадування: захист від повторного показу тієї ж пари. */
  private static final String PREFS_DELIVERED = "auto_schedule_delivered";
  private static final String KEY_DELIVERED = "delivered";

  /** Скільки пам'ятати показане нагадування (пари одного дня). */
  private static final long DELIVERED_TTL_MS = 6L * 60L * 60L * 1000L;

  /** Час щоденної перевірки. */
  private static final int CHECK_HOUR = 7;
  private static final int CHECK_MINUTE = 30;

  /** Код запиту щоденного будильника (має бути стабільним для скасування). */
  private static final int REQUEST_DAILY = 1;

  /** Код запиту тихого оновлення після занять. */
  private static final int REQUEST_AFTER_LESSONS = 2;

  /**
   * Нагадування, яке спрацювало із запізненням більше ніж на 30 хвилин,
   * вважаємо застарілим (наприклад, пристрій був вимкнений).
   */
  private static final long STALE_REMINDER_MS = 30L * 60L * 1000L;

  @Override
  public void onReceive(Context context, Intent intent) {
    Context app = context.getApplicationContext();
    String action = intent == null ? null : intent.getAction();

    if (ACTION_SHOW_REMINDER.equals(action)) {
      showReminder(app, intent);
      return;
    }

    if (ACTION_DAILY_CHECK.equals(action)) {
      // Наступний будильник ставимо одразу, навіть якщо перевірка впаде.
      scheduleDaily(app);
      // Нагадування зі сховища відновлюємо негайно: вони не мають
      // залежати від того, коли JobScheduler виділить мережу.
      restoreReminders(app);
      enqueue(app, ReminderJobService.JOB_DAILY);
      return;
    }

    if (ACTION_REFRESH_AFTER_LESSONS.equals(action)) {
      enqueue(app, ReminderJobService.JOB_SILENT);
      return;
    }

    if (Intent.ACTION_BOOT_COMPLETED.equals(action)
        || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
        || Intent.ACTION_TIME_CHANGED.equals(action)
        || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
      // Після перезавантаження/оновлення/зміни часу всі будильники
      // втрачаються або зсуваються — відновлюємо їх.
      scheduleDaily(app);
      restoreReminders(app);
      enqueue(app, ReminderJobService.JOB_BOOT);
    }
  }

  /**
   * Швидко відновлює нагадування й вечірнє оновлення зі збереженого
   * розкладу, не звертаючись до мережі.
   *
   * <p>Викликається після перезавантаження, оновлення застосунку, зміни
   * часу та разом із щоденним будильником. Так нагадування з'являються
   * навіть тоді, коли фонова job відкладена системою (Doze).</p>
   */
  static void restoreReminders(Context context) {
    Context app = context.getApplicationContext();
    Schedule stored = Storage.loadScheduleFD(app);
    LocalDate target = ReminderRules.targetDay(stored);

    int count = scheduleReminders(app, stored, target);
    if (target.equals(universityToday())) {
      // Вечірнє оновлення теж має існувати навіть без мережі вранці.
      scheduleAfterLessons(app, stored);
    }
    Log.i(TAG, "Нагадування зі сховища на " + target + ": " + count);
  }

  /** Ставить фонову job; якщо це не вдалося, пише причину в лог. */
  private static void enqueue(Context context, int jobId) {
    if (!ReminderJobService.enqueue(context, jobId)) {
      Log.w(TAG, "Не вдалося поставити фонову job " + jobId);
    }
  }

  // ------------------------------------------------------------------
  // Щоденна перевірка (7:30)
  // ------------------------------------------------------------------

  /**
   * Щоденна перевірка: свіжий розклад на сьогодні → нагадування.
   *
   * <p>Якщо завантажити не вдалося, використовується збережений розклад
   * на сьогодні. Якщо його немає — повертається {@code false}, і
   * {@link ReminderJobService} повторить перевірку після backoff. Повтор
   * також призначається, коли довелося взяти збережений розклад: тоді
   * нагадування вже стоять, але свіжі дані все одно варто дочекатися.</p>
   *
   * @return {@code true}, якщо перевірку завершено; {@code false} — треба повторити
   */
  static boolean dailyCheck(Context context) {
    if (Thread.currentThread().isInterrupted()) {
      Log.i(TAG, "Щоденну перевірку зупинено");
      return false;
    }

    Context app = context.getApplicationContext();
    UserData data = UserData.fromValues(Storage.loadUserData(app));
    if (data == null) {
      Log.w(TAG, "Не задано дані користувача");
      return true;
    }

    LocalDate today = universityToday();
    Schedule stored = Storage.loadScheduleFD(app);
    List<Schedule> fetchedDays = fetchDays(app, data, today);
    if (Thread.currentThread().isInterrupted()) {
      Log.i(TAG, "Щоденну перевірку зупинено");
      return false;
    }
    Schedule fetched = fetchedDays == null
        ? null
        : CreateSchedule.selectDay(fetchedDays, today);

    // Чи варто повторити запит, щоб отримати свіжіший розклад.
    boolean stale = false;
    if (fetchedDays == null) {
      if (!isSameProfile(app, data)) {
        // Профіль змінився, поки тривав запит: старі нагадування вже
        // неактуальні, а новий профіль оновиться окремо.
        Log.w(TAG, "Дані користувача змінилися — щоденну перевірку скасовано");
        return true;
      }
      if (ReminderRules.usableAsFallback(stored, today)) {
        Log.w(TAG, "Розклад не оновлено — використовуємо збережений на " + today);
        fetched = stored;
        stale = !ReminderRules.isEmpty(stored);
      } else {
        Log.w(TAG, "Розклад не оновлено — нагадування не плануються, буде повтор");
        return false;
      }
    } else if (ReminderRules.isEmpty(fetched)
        && !ReminderRules.isEmpty(stored)
        && ReminderRules.usableAsFallback(stored, today)) {
      // Порожня відповідь може бути тимчасовим збоєм сервера. Не втрачаємо
      // вже відомі пари на сьогодні: плануємо нагадування за збереженим
      // розкладом і повторимо запит пізніше. Порожній результат не пишемо
      // у сховище, щоб не зіпсувати кеш UI та час оновлення.
      Log.w(TAG, "Сервер повернув порожній розклад — використовуємо збережений на " + today);
      fetched = stored;
      stale = true;
    } else {
      persistFetched(app, fetchedDays, fetched);
    }

    int count = scheduleReminders(app, fetched, today);
    Log.i(TAG, "Щоденна перевірка " + today + ": нагадувань — " + count);

    scheduleAfterLessons(app, fetched);

    // Час тихого оновлення вже минув (наприклад, пристрій був вимкнений) —
    // одразу підтягуємо наступний день. Повторювати запит за сьогодні вже
    // немає сенсу.
    if (ReminderRules.afterLessonsMillis(fetched) <= System.currentTimeMillis()) {
      return silentRefresh(app);
    }
    return !stale;
  }

  /**
   * Стан після перезавантаження: якщо пари вже закінчилися — тихе
   * оновлення на наступний день, інакше звичайна щоденна перевірка.
   *
   * @return {@code true}, якщо перевірку завершено; {@code false} — треба повторити
   */
  static boolean bootCheck(Context context) {
    Context app = context.getApplicationContext();
    LocalDate target = ReminderRules.targetDay(Storage.loadScheduleFD(app));
    if (target.equals(universityToday())) {
      return dailyCheck(app);
    }
    return silentRefresh(app);
  }

  // ------------------------------------------------------------------
  // Тихе оновлення після занять
  // ------------------------------------------------------------------

  /**
   * Завантажує розклад на потрібний день (зазвичай наступний),
   * зберігає його і планує нагадування на цей день.
   *
   * <p>Саме це створює нагадування на завтра одразу після занять, не
   * чекаючи перевірки о 7:30.</p>
   *
   * @return {@code true}, якщо оновлення вдалося; {@code false} — треба повторити
   */
  static boolean silentRefresh(Context context) {
    if (Thread.currentThread().isInterrupted()) {
      Log.i(TAG, "Тихе оновлення зупинено");
      return false;
    }

    Context app = context.getApplicationContext();
    UserData data = UserData.fromValues(Storage.loadUserData(app));
    if (data == null) {
      Log.w(TAG, "Тихе оновлення: не задано дані користувача");
      return true;
    }

    LocalDate day = ReminderRules.targetDay(Storage.loadScheduleFD(app));
    LocalDate today = universityToday();
    if (day.isBefore(today)) {
      day = today;
    }

    List<Schedule> fetchedDays = fetchDays(app, data, day);
    if (Thread.currentThread().isInterrupted()) {
      Log.i(TAG, "Тихе оновлення зупинено");
      return false;
    }
    if (fetchedDays == null) {
      Log.w(TAG, "Тихе оновлення не вдалося: " + day);
      return false;
    }
    Schedule fetched = CreateSchedule.selectDay(fetchedDays, day);
    persistFetched(app, fetchedDays, fetched);

    int count = scheduleReminders(app, fetched, day);
    Log.i(TAG, "Тихе оновлення " + day + ": занять — "
        + (fetched.sched == null ? 0 : fetched.sched.size())
        + ", нагадувань — " + count);

    // Наступний щоденний будильник має існувати навіть якщо ланцюжок
    // о 7:30 з якоїсь причини обірвався.
    scheduleDaily(app);
    return true;
  }

  // ------------------------------------------------------------------
  // Сховище та сервер
  // ------------------------------------------------------------------

  /**
   * Завантажує розклад за діапазоном, який містить потрібний день.
   *
   * <p>Діапазон завжди містить типовий інтерфейсний тиждень
   * ({@code today .. today + 6}) і потрібний для нагадувань {@code day}.
   * Метод нічого не зберігає: рішення про fallback у разі порожньої
   * відповіді приймає викликач, і лише потім результат потрапляє у
   * сховище через {@link #persistFetched(Context, List, Schedule)}.</p>
   *
   * @return завантажені дні або {@code null}, якщо оновлення не вдалося
   */
  private static List<Schedule> fetchDays(Context context, UserData data, LocalDate day) {
    try {
      LocalDate today = universityToday();
      ScheduleRange range = ScheduleRange.covering(ScheduleRange.current(today), day);
      List<Schedule> days = new RetrieveSchedule().retrieve(data, range);

      // Поки тривав запит, користувач міг змінити роль/групу. Результат для
      // старих даних не можна зберігати: інакше він перезапише розклад і
      // нагадування нового профілю.
      if (!isSameProfile(context, data)) {
        Log.w(TAG, "Дані користувача змінилися — результат запиту відкинуто");
        return null;
      }
      return days;
    } catch (RuntimeException e) {
      Log.e(TAG, "Не вдалося оновити розклад на " + day, e);
      return null;
    }
  }

  /**
   * Зберігає щойно завантажений розклад для інтерфейсу та нагадувань.
   *
   * <p>Для режимів «Тиждень»/«День» дні зберігаються з прив'язкою до
   * відповідного діапазону (щоб інтерфейс міг гортати порожні дні в його
   * межах); для власного діапазону інтерфейс оновлює себе сам.</p>
   */
  private static void persistFetched(Context context, List<Schedule> days,
      Schedule fetched) {
    SchedulePeriod period = Storage.loadSchedulePeriod(context);
    if (period != SchedulePeriod.CUSTOM) {
      LocalDate today = universityToday();
      ScheduleRange uiRange = period == SchedulePeriod.DAY
          ? ScheduleRange.forDay(today)
          : ScheduleRange.current(today);
      Storage.saveScheduleWeek(context, days, uiRange);
    }
    Storage.saveScheduleFD(context, fetched);
  }

  /** @return {@code true}, якщо збережений профіль досі збігається з {@code requested} */
  private static boolean isSameProfile(Context context, UserData requested) {
    UserData current = UserData.fromValues(Storage.loadUserData(context));
    return requested != null && current != null
        && requested.toValues().equals(current.toValues());
  }

  /**
   * Оновлює денний розклад для нагадувань із уже завантаженого діапазону.
   *
   * <p>Викликається з {@code MainActivity} після ручного оновлення: увесь
   * діапазон зберігається для UI, а день — окремо для нагадувань.</p>
   *
   * @param context        контекст застосунку
   * @param days           розклад за діапазон; {@code null} ігнорується
   * @param requestedRange діапазон, за який щойно завантажено {@code days};
   *                       потрібен, щоб не робити висновків про дні поза ним
   */
  public static void scheduleFromDays(Context context, List<Schedule> days,
      ScheduleRange requestedRange) {
    if (days == null || requestedRange == null) {
      return;
    }

    Context app = context.getApplicationContext();
    LocalDate today = universityToday();
    if (!requestedRange.contains(today)) {
      // Діапазон не містить сьогодні, тому з нього не можна робити висновки
      // про нагадування на сьогодні/завтра. Старий scheduleFD не чіпаємо,
      // інакше оновлення архіву чи майбутнього періоду стерло б нагадування.
      return;
    }

    Schedule todaySchedule = CreateSchedule.selectDay(days, today);

    Schedule known = Storage.loadScheduleFD(app);
    if (known == null) {
      // Нагадувань ще немає — для вибору дня беремо сьогоднішній розклад.
      known = todaySchedule;
    }

    // Якщо у свіжому розкладі є пари на сьогодні, які ще не закінчилися,
    // плануємо нагадування саме на сьогодні, навіть коли старий розклад
    // уже завершився. Інакше нова пара на 14:20 була б пропущена.
    LocalDate target = ReminderRules.targetDayAfterRefresh(known, todaySchedule);

    // Вечірнє оновлення плануємо за сьогоднішнім розкладом, навіть якщо
    // нагадування вже стосуються наступного дня.
    scheduleAfterLessons(app, todaySchedule);

    if (!requestedRange.contains(target)) {
      // Цільовий день (зазвичай завтра) не входив у запит, тому не маємо
      // права перезаписувати його збережений розклад порожнім результатом.
      return;
    }

    Schedule targetSchedule = CreateSchedule.selectDay(days, target);
    Storage.saveScheduleFD(app, targetSchedule);
    scheduleReminders(app, targetSchedule, target);
  }

  private static LocalDate universityToday() {
    return LocalDate.now(Constants.UNIVERSITY_ZONE);
  }

  // ------------------------------------------------------------------
  // Нагадування
  // ------------------------------------------------------------------

  /**
   * Формує й планує нагадування для вказаного дня.
   *
   * <p>Використовується щоденною перевіркою, тихим оновленням і ручним
   * оновленням розкладу в {@code MainActivity}.</p>
   *
   * @return кількість запланованих нагадувань
   */
  public static int scheduleReminders(Context context, Schedule schedule, LocalDate day) {
    if (!SettingsStore.isNotificationsEnabled(context)) {
      cancelReminders(context);
      NotificationSender.cancelAll(context);
      return 0;
    }
    List<Message> messages = new FormingMessage().forming(context, schedule, day);
    new ReminderFactory(context).run(messages);
    return messages.size();
  }

  /**
   * Скасовує всі заплановані нагадування, не чіпаючи фонові оновлення
   * розкладу. Використовується, коли нагадування вимкнено в налаштуваннях.
   */
  public static void cancelReminders(Context context) {
    if (context == null) {
      return;
    }
    new ReminderFactory(context).run(Collections.<Message>emptyList());
  }

  /**
   * Зберігає прапорець нагадувань і одразу синхронізує заплановані
   * будильники: вимикає їх або відновлює зі збереженого розкладу.
   *
   * <p>Майбутній перемикач у налаштуваннях має викликати саме цей метод,
   * щоб не забути скасувати чи відновити нагадування.</p>
   */
  public static void setNotificationsEnabled(Context context, boolean enabled) {
    if (context == null) {
      return;
    }
    Context app = context.getApplicationContext();
    if (app == null) {
      app = context;
    }
    SettingsStore.setNotificationsEnabled(app, enabled);
    if (enabled) {
      restoreReminders(app);
    } else {
      cancelReminders(app);
      NotificationSender.cancelAll(app);
    }
  }

  /** Показує нагадування, яке спрацювало. */
  private static void showReminder(Context context, Intent intent) {
    if (!SettingsStore.isNotificationsEnabled(context)) {
      return;
    }
    String message = intent.getStringExtra(EXTRA_MESSAGE);
    long time = intent.getLongExtra(EXTRA_TIME, 0L);
    if (message == null || message.trim().isEmpty()) {
      return;
    }

    long now = System.currentTimeMillis();
    if (time > 0 && now - time > STALE_REMINDER_MS) {
      return;
    }

    // Та сама пара могла бути перепланована кілька разів (щоденна
    // перевірка, тихе оновлення, ручне оновлення). Показуємо лише перше
    // нагадування, інакше користувач отримує два повідомлення поспіль.
    // Ключ прив'язаний до профілю, щоб після зміни групи/викладача пара в
    // тому самому слоті не вважалася вже показаною.
    String key = intent.getStringExtra(EXTRA_KEY);
    String deliveredKey = scopedDeliveredKey(context, key);
    if (deliveredKey != null && isDelivered(context, deliveredKey, now)) {
      Log.i(TAG, "Нагадування вже показано: " + key);
      return;
    }

    ZonedDateTime when = time > 0
        ? Instant.ofEpochMilli(time).atZone(Constants.UNIVERSITY_ZONE)
        : ZonedDateTime.now(Constants.UNIVERSITY_ZONE);
    if (new NotificationSender(context).send(new Message(key, message, when))
        && deliveredKey != null) {
      markDelivered(context, deliveredKey, now);
    }
  }

  /** Ключ доставленого нагадування з урахуванням поточного профілю. */
  private static String scopedDeliveredKey(Context context, String key) {
    if (key == null) {
      return null;
    }
    List<String> profile = Storage.loadUserData(context);
    return String.valueOf(profile) + "|" + key;
  }

  /** Забуває показані нагадування, наприклад після зміни профілю. */
  public static void clearDelivered(Context context) {
    deliveredPrefs(context).edit().remove(KEY_DELIVERED).apply();
  }

  /** @return {@code true}, якщо нагадування з цим ключем уже показували */
  private static boolean isDelivered(Context context, String key, long now) {
    for (String entry : loadDelivered(context, now)) {
      int separator = entry.indexOf('|');
      if (separator > 0 && entry.substring(separator + 1).equals(key)) {
        return true;
      }
    }
    return false;
  }

  private static void markDelivered(Context context, String key, long now) {
    Set<String> delivered = loadDelivered(context, now);
    delivered.add(now + "|" + key);
    deliveredPrefs(context).edit().putStringSet(KEY_DELIVERED, delivered).apply();
  }

  /** Читає показані нагадування, відкидаючи застарілі записи. */
  private static Set<String> loadDelivered(Context context, long now) {
    Set<String> stored = deliveredPrefs(context)
        .getStringSet(KEY_DELIVERED, Collections.<String>emptySet());
    Set<String> fresh = new HashSet<>();
    for (String entry : stored) {
      int separator = entry == null ? -1 : entry.indexOf('|');
      if (separator <= 0) {
        continue;
      }
      long when;
      try {
        when = Long.parseLong(entry.substring(0, separator));
      } catch (NumberFormatException e) {
        continue;
      }
      if (when <= now + 60_000L && now - when <= DELIVERED_TTL_MS) {
        fresh.add(entry);
      }
    }
    return fresh;
  }

  private static SharedPreferences deliveredPrefs(Context context) {
    return context.getApplicationContext()
        .getSharedPreferences(PREFS_DELIVERED, Context.MODE_PRIVATE);
  }

  // ------------------------------------------------------------------
  // Будильники
  // ------------------------------------------------------------------

  /**
   * Планує тихе оновлення після останньої пари (або о 16:00, якщо пар
   * сьогодні немає).
   *
   * <p>Попередній будильник скасовується, тому повторний виклик не
   * створює дублікатів. Викликати треба з розкладом на сьогодні.</p>
   */
  public static void scheduleAfterLessons(Context context, Schedule schedule) {
    Context app = context.getApplicationContext();
    AlarmManager alarmManager = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
    if (alarmManager == null) {
      return;
    }

    PendingIntent pendingIntent = afterLessonsIntent(app);
    alarmManager.cancel(pendingIntent);

    long triggerAt = ReminderRules.afterLessonsMillis(schedule);
    if (triggerAt <= System.currentTimeMillis()) {
      Log.i(TAG, "Час тихого оновлення вже минув");
      return;
    }

    ReminderFactory.setAlarm(alarmManager, triggerAt, pendingIntent);
    Log.i(TAG, "Тихе оновлення заплановано на " + triggerAt);
  }

  /** Скасовує заплановане тихе оновлення, наприклад після зміни профілю. */
  public static void cancelAfterLessons(Context context) {
    Context app = context.getApplicationContext();
    AlarmManager alarmManager = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
    if (alarmManager == null) {
      return;
    }
    alarmManager.cancel(afterLessonsIntent(app));
  }

  private static PendingIntent afterLessonsIntent(Context app) {
    Intent intent = new Intent(app, ReminderReceiver.class)
        .setAction(ACTION_REFRESH_AFTER_LESSONS);
    return PendingIntent.getBroadcast(app, REQUEST_AFTER_LESSONS, intent,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  /**
   * Ставить наступний щоденний будильник на 7:30.
   *
   * <p>Викликається з {@code MainActivity}, після спрацювання будильника,
   * після перезавантаження пристрою та після тихого оновлення.</p>
   */
  public static void scheduleDaily(Context context) {
    Context app = context.getApplicationContext();
    AlarmManager alarmManager = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
    if (alarmManager == null) {
      return;
    }

    Intent intent = new Intent(app, ReminderReceiver.class)
        .setAction(ACTION_DAILY_CHECK);
    PendingIntent pendingIntent = PendingIntent.getBroadcast(app, REQUEST_DAILY, intent,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    alarmManager.cancel(pendingIntent);
    long triggerAt = nextDailyCheckMillis();
    ReminderFactory.setAlarm(alarmManager, triggerAt, pendingIntent);
    Log.i(TAG, "Щоденна перевірка запланована на " + triggerAt);
  }

  /** @return найближчі 7:30 у поточному часовому поясі */
  private static long nextDailyCheckMillis() {
    ZonedDateTime now = ZonedDateTime.now(Constants.UNIVERSITY_ZONE);
    ZonedDateTime next = now.withHour(CHECK_HOUR)
        .withMinute(CHECK_MINUTE)
        .withSecond(0)
        .withNano(0);
    if (!next.isAfter(now)) {
      next = next.plusDays(1);
    }
    return next.toInstant().toEpochMilli();
  }

  /** День, за який треба завантажити розклад (для кнопки ручного оновлення). */
  public static LocalDate targetDay(Schedule known) {
    return ReminderRules.targetDay(known);
  }
}
