package com.auto.schedule;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.data.GroupCourse;
import com.auto.schedule.data.GroupSubgroup;
import com.auto.schedule.data.ObjectListClient;
import com.auto.schedule.data.ObjectListParser;
import com.auto.schedule.data.RetrieveSchedule;
import com.auto.schedule.data.ScheduleRange;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.LessonStatus;
import com.auto.schedule.model.Schedule;
import com.auto.schedule.model.SchedulePeriod;
import com.auto.schedule.model.Student;
import com.auto.schedule.model.Teacher;
import com.auto.schedule.model.UserData;
import com.auto.schedule.reminder.ReminderReceiver;
import com.auto.schedule.settings.AppLocale;
import com.auto.schedule.settings.Language;
import com.auto.schedule.settings.SettingsStore;
import com.auto.schedule.settings.ThemeMode;
import com.auto.schedule.ui.CalendarModel;
import com.auto.schedule.ui.DayPager;
import com.auto.schedule.ui.SlidingIndicator;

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
 * (місяці з розкладом або вибір діапазону) і «Профіль» (дані
 * користувача та дії). Під час запуску
 * одразу відкривається «Розклад» на сьогодні — окремого меню немає.
 * Вкладки не перестворюються, а лише перемикають видимість, тому стан
 * (зокрема логотип у шапці дня) зберігається між переходами.</p>
 *
 * <p>Інтерфейс працює з розкладом за діапазоном дат
 * ({@code List<Schedule>}), а нагадування — лише з денним
 * ({@code Schedule}). Після кожного оновлення весь діапазон зберігається
 * для UI, а потрібний день — окремо для нагадувань.</p>
 */
public class MainActivity extends Activity {

  private static final DateTimeFormatter STAMP_FORMAT =
      DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

  private static final DateTimeFormatter DAY_NUMBER_FORMAT =
      DateTimeFormatter.ofPattern("dd");

  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("HH:mm");

  /** Часи, які показуються завжди, навіть якщо пари немає. */
  private static final LocalTime[] FIXED_TIMES = {
      LocalTime.of(8, 0),
      LocalTime.of(9, 30),
      LocalTime.of(11, 0),
      LocalTime.of(12, 50),
      LocalTime.of(14, 20)
  };

  /** Клітинки вибору курсу 1–6 у порядку зростання. */
  private static final int[] COURSE_VIEW_IDS = {
      R.id.profile_course_1,
      R.id.profile_course_2,
      R.id.profile_course_3,
      R.id.profile_course_4,
      R.id.profile_course_5,
      R.id.profile_course_6
  };

  /** Клітинки вибору навчальної підгрупи 1–2 у порядку зростання. */
  private static final int[] LESSON_SUBGROUP_VIEW_IDS = {
      R.id.profile_lesson_subgroup_1,
      R.id.profile_lesson_subgroup_2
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

  /** Тривалість переїзду будь-якої підсвітки вибору. */
  private static final long QUICK_ANIMATION_MS = 90L;

  private static final String STATE_TAB = "tab";
  private static final String STATE_DATE = "date";
  private static final String STATE_PICKER_OPEN = "pickerOpen";
  private static final String STATE_PICKER_CHOOSING_END = "pickerChoosingEnd";
  private static final String STATE_PICKER_START = "pickerStart";
  private static final String STATE_PICKER_END = "pickerEnd";
  private static final String STATE_SETTINGS_OPEN = "settingsOpen";

  /** Вкладки нижньої навігації. */
  private enum Tab {
    DAY,
    CALENDAR,
    PROFILE
  }

  /** Дані користувача, для якого завантажується розклад. */
  private UserData data;

  /** Поточне триденне вікно розкладу (день-1, день, день+1) зі сховища. */
  private Map<LocalDate, Schedule> window = Collections.emptyMap();

  /** Активний період календаря та власний діапазон для «На вибір». */
  private SchedulePeriod period = SchedulePeriod.WEEK;
  private ScheduleRange customRange;

  /** Тимчасовий стан пікера «На вибір» (не зберігається до «готово»). */
  private boolean pickerOpen;
  private boolean pickerChoosingEnd;
  private LocalDate pickerStart;
  private LocalDate pickerEnd;

  /** Номер останнього запиту, щоб відкидати застарілі відповіді. */
  private int scheduleRequestId;

  /** Текст, який показується на вкладці профілю. */
  private String statusText = "";

  /** Логотипи в шапках дня та профілю, куди прилітає стартовий логотип. */
  private View headerLogo;
  private View profileLogo;

  /** Шар стартового екрана та логотип, що летить. */
  private View splashOverlay;
  private View splashLogo;

  private View tabDay;
  private View tabCalendar;
  private View tabProfile;

  /** Спільна підсвітка активної вкладки та її анімація переїзду. */
  private SlidingIndicator tabIndicator;

  private View screenDay;
  private View screenCalendar;
  private View screenProfile;
  private View screenSettings;
  private View bottomNav;

  private LinearLayout calendarContainer;
  private ScrollView calendarScroll;
  private TextView profileInfo;

  /** Пагер денного розкладу та підготовлений сусідній день для свайпу. */
  private DayPager dayPager;
  private LocalDate preparedNeighborDate;
  private Map<LocalDate, Schedule> preparedNeighborWindow = Collections.emptyMap();

  /** Шапка календаря: звичайний вигляд і вибір діапазону. */
  private View calendarNormalBar;
  private View calendarPickerBar;
  private TextView calendarRangeText;
  private TextView calendarPeriodField;
  private ListPopupWindow periodPopup;
  private ArrayAdapter<String> periodAdapter;
  private TextView calendarPickerPrompt;
  private TextView calendarDone;

  /** Кнопка оновлення в шапці дня та її анімація обертання. */
  private ImageView refreshButton;
  private ObjectAnimator refreshAnimation;

  /** Поля профілю: роль і залежні від неї дані. */
  private TextView roleStudent;
  private TextView roleTeacher;
  private SlidingIndicator roleIndicator;
  private boolean teacherSelected;
  private TextView facultyField;
  private ListPopupWindow facultyPopup;
  private ArrayAdapter<String> facultyAdapter;
  private int facultySelection = -1;
  private final TextView[] courseButtons = new TextView[COURSE_VIEW_IDS.length];
  private SlidingIndicator courseIndicator;
  private int selectedCourse;
  private final TextView[] lessonSubgroupButtons =
      new TextView[LESSON_SUBGROUP_VIEW_IDS.length];
  private SlidingIndicator lessonSubgroupIndicator;
  private int selectedLessonSubgroup;
  private View groupNumberSection;
  private LinearLayout groupNumberRow;
  private SlidingIndicator groupNumberIndicator;
  private final List<Integer> groupNumberOptions = new ArrayList<>();
  private final List<TextView> groupNumberButtons = new ArrayList<>();
  private int selectedGroupNumber;
  private TextView groupField;
  private ListPopupWindow groupPopup;
  private ArrayAdapter<String> groupAdapter;
  private final List<String> groupOptions = new ArrayList<>();
  private List<String> facultyGroups = Collections.emptyList();
  private List<String> facultyCourseGroups = Collections.emptyList();
  private String selectedGroup;
  private int groupRequestId;

  private TextView departmentField;
  private ListPopupWindow departmentPopup;
  private ArrayAdapter<String> departmentAdapter;
  private int departmentSelection = -1;
  private TextView teacherField;
  private ListPopupWindow teacherPopup;
  private ArrayAdapter<String> teacherAdapter;
  private final List<String> teacherOptions = new ArrayList<>();
  private String selectedTeacher;
  private String legacyTeacherName = "";
  private int teacherRequestId;

  private View studentFields;
  private View teacherFields;

  /** Ідентифікатори факультетів у тому ж порядку, що й у списку. */
  private final List<String> facultyIds = new ArrayList<>();
  private final List<String> facultyNames = new ArrayList<>();
  private final List<String> departmentNames = new ArrayList<>();

  /** Активна вкладка, день на вкладці «Розклад» і стан завантаження. */
  private Tab tab = Tab.DAY;
  private LocalDate dayDate = LocalDate.now(Constants.UNIVERSITY_ZONE);
  private boolean loading;

  /** Чи відкрито окремий екран налаштувань поверх вкладок. */
  private boolean settingsOpen;

  /**
   * Застосовує збережену тему та мову до конфігурації контексту: ресурси
   * {@code values-night} і {@code values-en} підхоплюються без зміни
   * наявних макетів і фонів.
   */
  @Override
  protected void attachBaseContext(Context newBase) {
    if (newBase == null) {
      super.attachBaseContext(null);
      return;
    }
    Configuration config = new Configuration(newBase.getResources().getConfiguration());
    int nightMode = SettingsStore.getTheme(newBase) == ThemeMode.DARK
        ? Configuration.UI_MODE_NIGHT_YES
        : Configuration.UI_MODE_NIGHT_NO;
    config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | nightMode;
    config = AppLocale.apply(config, SettingsStore.getLanguage(newBase));
    super.attachBaseContext(newBase.createConfigurationContext(config));
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    // Спочатку фарбуємо системні панелі, щоб у темній темі не було
    // короткого блимання світлих іконок до появи вмісту.
    applySystemBarColors();
    setContentView(R.layout.activity_main);

    headerLogo = findViewById(R.id.header_logo);
    profileLogo = findViewById(R.id.profile_logo);
    splashOverlay = findViewById(R.id.splash_overlay);
    splashLogo = findViewById(R.id.splash_logo);

    tabDay = findViewById(R.id.tab_day);
    tabCalendar = findViewById(R.id.tab_calendar);
    tabProfile = findViewById(R.id.tab_profile);
    tabIndicator = new SlidingIndicator(findViewById(R.id.tab_indicator), QUICK_ANIMATION_MS);
    roleIndicator = new SlidingIndicator(findViewById(R.id.profile_role_indicator),
        QUICK_ANIMATION_MS);
    courseIndicator = new SlidingIndicator(findViewById(R.id.profile_course_indicator),
        QUICK_ANIMATION_MS);
    lessonSubgroupIndicator = new SlidingIndicator(
        findViewById(R.id.profile_lesson_subgroup_indicator), QUICK_ANIMATION_MS);
    groupNumberIndicator = new SlidingIndicator(
        findViewById(R.id.profile_group_number_indicator), QUICK_ANIMATION_MS);

    tintTabIcons();

    screenDay = findViewById(R.id.screen_day);
    screenCalendar = findViewById(R.id.screen_calendar);
    screenProfile = findViewById(R.id.screen_profile);
    screenSettings = findViewById(R.id.screen_settings);
    bottomNav = findViewById(R.id.bottom_nav);

    dayPager = findViewById(R.id.day_pager);
    calendarScroll = findViewById(R.id.calendar_scroll);
    calendarContainer = findViewById(R.id.calendar_container);
    calendarNormalBar = findViewById(R.id.calendar_normal_bar);
    calendarPickerBar = findViewById(R.id.calendar_picker_bar);
    calendarRangeText = findViewById(R.id.calendar_range_text);
    calendarPeriodField = findViewById(R.id.calendar_period_field);
    calendarPickerPrompt = findViewById(R.id.calendar_picker_prompt);
    calendarDone = findViewById(R.id.calendar_done);
    profileInfo = findViewById(R.id.profile_info);
    refreshButton = findViewById(R.id.btn_refresh);

    roleStudent = findViewById(R.id.profile_role_student);
    roleTeacher = findViewById(R.id.profile_role_teacher);
    facultyField = findViewById(R.id.profile_faculty);
    groupNumberSection = findViewById(R.id.profile_group_number_section);
    groupNumberRow = findViewById(R.id.profile_group_number_row);
    groupField = findViewById(R.id.profile_group);
    departmentField = findViewById(R.id.profile_department);
    teacherField = findViewById(R.id.profile_teacher_name);
    studentFields = findViewById(R.id.profile_student_fields);
    teacherFields = findViewById(R.id.profile_teacher_fields);

    if (savedInstanceState != null) {
      tab = parseTab(savedInstanceState.getString(STATE_TAB));
      dayDate = readDate(savedInstanceState.getString(STATE_DATE));
      pickerOpen = savedInstanceState.getBoolean(STATE_PICKER_OPEN);
      pickerChoosingEnd = savedInstanceState.getBoolean(STATE_PICKER_CHOOSING_END);
      pickerStart = readOptionalDate(savedInstanceState.getString(STATE_PICKER_START));
      pickerEnd = readOptionalDate(savedInstanceState.getString(STATE_PICKER_END));
      settingsOpen = savedInstanceState.getBoolean(STATE_SETTINGS_OPEN);
    }

    tabDay.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        dayDate = defaultDayDate();
        loadWindow(dayDate);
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

    // Шестерня в шапці профілю відкриває окремий екран налаштувань.
    findViewById(R.id.profile_settings).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        openSettings();
      }
    });

    findViewById(R.id.settings_back).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        closeSettings();
      }
    });

    refreshButton.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        updateSchedule();
      }
    });

    findViewById(R.id.btn_save_profile).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        saveProfile();
      }
    });

    setupSettingsControls();
    setupDayPager();
    setupCalendarPeriod();

    loader();
    if (savedInstanceState == null) {
      dayDate = defaultDayDate();
    }
    loadWindow(dayDate);
    setupProfileForm();
    fillProfileForm();
    draving();

    // Без даних користувача відкриваємо профіль, щоб їх можна було ввести.
    if (savedInstanceState == null && data == null) {
      tab = Tab.PROFILE;
    }
    final boolean restoreSettings = settingsOpen;
    showTab(tab);
    // showTab завжди закриває налаштування, тому відновлюємо збережений стан.
    if (restoreSettings) {
      openSettings();
    }

    ReminderReceiver.scheduleDaily(this);

    final Runnable afterSplash = new Runnable() {
      @Override
      public void run() {
        requestNotificationPermission();
        warnIfNotificationsDisabled();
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

    // Фонові job оновлюють розклад у сховищі. Підхоплюємо ці зміни при
    // поверненні в застосунок і, якщо запит ще не триває, запускаємо
    // тихе оновлення. Активний фоновий запит не дублюємо.
    if (data != null) {
      loadWindow(dayDate);
      renderTab();
      if (!loading) {
        refreshSchedule(true);
      }
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putString(STATE_TAB, tab.name());
    outState.putString(STATE_DATE, dayDate.toString());
    outState.putBoolean(STATE_PICKER_OPEN, pickerOpen);
    outState.putBoolean(STATE_PICKER_CHOOSING_END, pickerChoosingEnd);
    outState.putString(STATE_PICKER_START,
        pickerStart == null ? null : pickerStart.toString());
    outState.putString(STATE_PICKER_END,
        pickerEnd == null ? null : pickerEnd.toString());
    outState.putBoolean(STATE_SETTINGS_OPEN, settingsOpen);
  }

  @Override
  public void onBackPressed() {
    // З налаштувань «назад» повертає на профіль, не змінюючи день розкладу.
    if (settingsOpen) {
      closeSettings();
      return;
    }
    // Під час вибору діапазону «назад» закриває пікер, не залишаючи календар.
    if (tab == Tab.CALENDAR && pickerOpen) {
      cancelPicker();
      return;
    }
    // З календаря та профілю «назад» повертає на початковий день періоду.
    if (tab != Tab.DAY) {
      dayDate = defaultDayDate();
      loadWindow(dayDate);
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
   * Показує стартовий екран і переносить логотип у шапку активного екрана.
   *
   * @param onFinished дія, яку треба виконати після зникнення стартового екрана
   */
  private void playSplash(final Runnable onFinished) {
    splashOverlay.setVisibility(View.VISIBLE);
    headerLogo.setAlpha(0f);
    profileLogo.setAlpha(0f);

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

  /** Анімує логотип з центру в його місце в шапці активного екрана. */
  private void flyLogoToHeader(final Runnable onFinished) {
    final View targetLogo = tab == Tab.PROFILE ? profileLogo : headerLogo;
    int[] headerLocation = new int[2];
    int[] splashLocation = new int[2];
    targetLogo.getLocationInWindow(headerLocation);
    splashLogo.getLocationInWindow(splashLocation);

    float headerCenterX = headerLocation[0] + targetLogo.getWidth() / 2f;
    float headerCenterY = headerLocation[1] + targetLogo.getHeight() / 2f;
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

            // Логотип уже на місці: показуємо справжні обидві шапки й прибираємо шар.
            headerLogo.setAlpha(1f);
            profileLogo.setAlpha(1f);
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

  /** Підтягує збережені дані та налаштування календаря зі сховища. */
  private void loader() {
    data = UserData.fromValues(Storage.loadUserData(this));
    period = Storage.loadSchedulePeriod(this);
    customRange = Storage.loadCustomScheduleRange(this);
    if (period == SchedulePeriod.CUSTOM && customRange == null) {
      period = SchedulePeriod.WEEK;
      Storage.saveSchedulePeriod(this, period);
    }
  }

  /** Завантажує з диска триденне вікно навколо вказаної дати. */
  private void loadWindow(LocalDate date) {
    Map<LocalDate, Schedule> loaded = Storage.loadSchedule3Days(this, date);
    window = loaded == null ? Collections.<LocalDate, Schedule>emptyMap() : loaded;
  }

  /**
   * Оновлює текст унизу профілю: стан розкладу та час оновлення.
   * Час береться з окремого запису сховища, а не з днів розкладу.
   */
  private void draving() {
    StringBuilder text = new StringBuilder();
    if (loading) {
      text.append(getString(R.string.profile_status_loading));
    } else {
      int dayCount = Storage.countScheduleDays(this);
      int lessons = Storage.countLessons(this);
      ZonedDateTime updated = Storage.loadScheduleUpdateTime(this);
      if (updated == null && dayCount == 0 && lessons == 0) {
        text.append(getString(R.string.profile_status_empty));
      } else {
        text.append(getString(R.string.profile_status_summary,
            dayCount,
            getString(dayCount == 1
                ? R.string.profile_days_one : R.string.profile_days_many),
            lessons,
            getString(lessons == 1
                ? R.string.profile_lessons_one : R.string.profile_lessons_many)));
        if (updated != null) {
          text.append('\n').append(getString(R.string.profile_updated,
              STAMP_FORMAT.format(updated)));
        }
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
    if (pickerOpen && target != Tab.CALENDAR) {
      cancelPicker();
    }
    boolean tabChanged = tab != target;
    tab = target;

    // Будь-який перехід на звичайну вкладку закриває налаштування
    // і повертає нижню навігацію.
    settingsOpen = false;
    screenSettings.setVisibility(View.GONE);
    bottomNav.setVisibility(View.VISIBLE);

    screenDay.setVisibility(target == Tab.DAY ? View.VISIBLE : View.GONE);
    screenCalendar.setVisibility(target == Tab.CALENDAR ? View.VISIBLE : View.GONE);
    screenProfile.setVisibility(target == Tab.PROFILE ? View.VISIBLE : View.GONE);

    tabDay.setSelected(target == Tab.DAY);
    tabCalendar.setSelected(target == Tab.CALENDAR);
    tabProfile.setSelected(target == Tab.PROFILE);

    moveTabIndicator(tabChanged);
    if (target == Tab.PROFILE) {
      syncProfileIndicatorsAfterLayout();
    }
    renderTab();
  }

  /** @return кнопка вкладки, під яку треба поставити підсвітку */
  private View tabView(Tab target) {
    switch (target) {
      case CALENDAR:
        return tabCalendar;
      case PROFILE:
        return tabProfile;
      default:
        return tabDay;
    }
  }

  /**
   * Пересуває спільну підсвітку під активну вкладку. На першому layout
   * розміри кнопок ще нульові, тому позиція виставляється після розмітки
   * без анімації.
   */
  private void moveTabIndicator(boolean animate) {
    final View target = tabView(tab);
    if (target == null || tabIndicator == null) {
      return;
    }
    if (target.getWidth() == 0) {
      // Чекаємо розмітки, але не крутимо повторні post, поки панель
      // прихована екраном налаштувань.
      if (bottomNav != null && bottomNav.getVisibility() == View.VISIBLE) {
        afterNextLayout(target, new Runnable() {
          @Override
          public void run() {
            moveTabIndicator(false);
          }
        });
      }
      return;
    }
    tabIndicator.moveTo(target, animate);
  }

  /** Виконує дію після наступної розмітки {@code view} (один раз). */
  private static void afterNextLayout(View view, final Runnable action) {
    view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
      @Override
      public void onLayoutChange(View v, int left, int top, int right, int bottom,
          int oldLeft, int oldTop, int oldRight, int oldBottom) {
        v.removeOnLayoutChangeListener(this);
        action.run();
      }
    });
  }

  /** Виставляє всі підсвітки профілю без анімації. */
  private void syncProfileIndicators() {
    updateRoleFields(false);
    updateCourseSelection(false);
    updateLessonSubgroupSelection(false);
    updateGroupNumberSelection(false);
  }

  /** Після показу вкладки профілю розміри ще нульові — чекаємо розмітки. */
  private void syncProfileIndicatorsAfterLayout() {
    if (roleStudent.getWidth() > 0) {
      syncProfileIndicators();
      return;
    }
    afterNextLayout(screenProfile, new Runnable() {
      @Override
      public void run() {
        if (tab == Tab.PROFILE && !settingsOpen) {
          syncProfileIndicators();
        }
      }
    });
  }

  /**
   * Відкриває окремий екран налаштувань поверх вкладок: вкладки ховаються,
   * нижня навігація зникає, а активна вкладка (профіль) запам'ятовується,
   * щоб «назад» повернув саме на неї.
   */
  private void openSettings() {
    dismissPopups();
    if (pickerOpen) {
      cancelPicker();
    }
    settingsOpen = true;
    screenDay.setVisibility(View.GONE);
    screenCalendar.setVisibility(View.GONE);
    screenProfile.setVisibility(View.GONE);
    screenSettings.setVisibility(View.VISIBLE);
    bottomNav.setVisibility(View.GONE);
    renderScheduleStatus();
  }

  /** Закриває налаштування і повертає активну вкладку з нижньою навігацією. */
  private void closeSettings() {
    if (!settingsOpen) {
      return;
    }
    showTab(tab);
  }

  /** Малює вміст активної вкладки. */
  private void renderTab() {
    switch (tab) {
      case CALENDAR:
        renderCalendar();
        break;
      case PROFILE:
        renderScheduleStatus();
        break;
      default:
        renderDay();
        break;
    }
  }

  private void renderDay() {
    renderDayPage(dayPager.getActive(), dayDate, window);
  }

  /** Малює один день у вказану сторінку пагера. */
  private void renderDayPage(DayPager.Page page, LocalDate date,
      Map<LocalDate, Schedule> dayWindow) {
    page.weekday.setText(capitalize(
        DateTimeFormatter.ofPattern("EEEE", currentLocale()).format(date)));
    page.number.setText(DAY_NUMBER_FORMAT.format(date));

    page.container.removeAllViews();
    Schedule day = dayWindow.get(date);
    if (day == null) {
      showEmptyState(page.container);
      return;
    }

    List<Lesson> lessons = day.sched;
    Map<LocalTime, List<Lesson>> byStart = groupByStart(lessons);

    // Статуси фіксуються на момент малювання екрана.
    ZonedDateTime now = ZonedDateTime.now(Constants.UNIVERSITY_ZONE);
    for (LocalTime time : slotTimes(lessons)) {
      page.container.addView(slotRow(page.container, time, byStart.get(time), now));
    }
  }

  private void renderCalendar() {
    updateCalendarTopBar();
    calendarContainer.removeAllViews();

    if (pickerOpen) {
      renderPickerCalendar();
    } else {
      renderNormalCalendar();
    }
  }

  /** Оновлює шапку календаря відповідно до режиму та вибраного періоду. */
  private void updateCalendarTopBar() {
    if (pickerOpen) {
      calendarNormalBar.setVisibility(View.GONE);
      calendarPickerBar.setVisibility(View.VISIBLE);
      calendarPickerPrompt.setText(pickerChoosingEnd
          ? R.string.calendar_pick_to
          : R.string.calendar_pick_from);
      boolean doneEnabled = pickerChoosingEnd
          ? pickerEnd != null
          : pickerStart != null;
      calendarDone.setEnabled(doneEnabled);
      if (doneEnabled) {
        calendarDone.setBackgroundResource(R.drawable.bg_calendar_done);
        calendarDone.setTextColor(getColor(R.color.text_on_button));
      } else {
        calendarDone.setBackground(null);
        calendarDone.setTextColor(getColor(R.color.calendar_inactive_text));
      }
      return;
    }

    calendarNormalBar.setVisibility(View.VISIBLE);
    calendarPickerBar.setVisibility(View.GONE);
    calendarRangeText.setText(activeRange().displayText());
    calendarPeriodField.setText(periodLabel(period));
  }

  /** Звичайний календар: лише місяці, у яких є заняття. */
  private void renderNormalCalendar() {
    Set<LocalDate> lessonDays = Storage.loadLessonDays(this);
    List<YearMonth> months = CalendarModel.monthsWithLessons(lessonDays);
    if (months.isEmpty()) {
      showCalendarEmptyState();
      return;
    }

    LocalDate today = LocalDate.now(Constants.UNIVERSITY_ZONE);
    for (YearMonth month : months) {
      addMonth(calendarContainer, month, lessonDays, today, false);
    }
  }

  /** Календар вибору діапазону: увесь навчальний рік, вересень–червень. */
  private void renderPickerCalendar() {
    LocalDate today = LocalDate.now(Constants.UNIVERSITY_ZONE);
    Set<LocalDate> lessonDays = Storage.loadLessonDays(this);
    for (YearMonth month : CalendarModel.academicMonths(today)) {
      addMonth(calendarContainer, month, lessonDays, today, true);
    }
  }

  private void showCalendarEmptyState() {
    View empty = getLayoutInflater().inflate(R.layout.view_empty_schedule,
        calendarContainer, false);
    TextView message = empty.findViewById(R.id.empty_message);
    if (data == null) {
      message.setText(R.string.user_data_missing);
    } else if (loading) {
      message.setText(R.string.schedule_loading);
    } else {
      message.setText(R.string.calendar_empty);
    }
    calendarContainer.addView(empty);
  }

  private ScheduleRange activeRange() {
    switch (period) {
      case DAY:
        return ScheduleRange.forDay(LocalDate.now(Constants.UNIVERSITY_ZONE));
      case CUSTOM:
        return customRange == null ? ScheduleRange.current() : customRange;
      case WEEK:
      default:
        return ScheduleRange.current();
    }
  }

  private String periodLabel(SchedulePeriod value) {
    switch (value) {
      case DAY:
        return getString(R.string.calendar_period_day);
      case CUSTOM:
        return getString(R.string.calendar_period_custom);
      case WEEK:
      default:
        return getString(R.string.calendar_period_week);
    }
  }

  /** Готує випадаючий список періодів і кнопки режиму «На вибір». */
  private void setupCalendarPeriod() {
    final String[] labels = {
        getString(R.string.calendar_period_week),
        getString(R.string.calendar_period_day),
        getString(R.string.calendar_period_custom)
    };
    periodAdapter = new ArrayAdapter<>(this,
        R.layout.item_faculty_spinner, labels);
    periodAdapter.setDropDownViewResource(R.layout.item_faculty_spinner);

    periodPopup = new ListPopupWindow(this);
    periodPopup.setAdapter(periodAdapter);
    periodPopup.setAnchorView(calendarPeriodField);
    periodPopup.setModal(true);
    periodPopup.setInputMethodMode(ListPopupWindow.INPUT_METHOD_NOT_NEEDED);
    periodPopup.setDropDownGravity(Gravity.END);
    periodPopup.setVerticalOffset(dp(4));
    periodPopup.setBackgroundDrawable(getDrawable(R.drawable.bg_faculty_popup));
    periodPopup.setOnItemClickListener(new AdapterView.OnItemClickListener() {
      @Override
      public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
        if (periodPopup != null) {
          periodPopup.dismiss();
        }
        SchedulePeriod[] values = SchedulePeriod.values();
        if (position >= 0 && position < values.length) {
          choosePeriod(values[position]);
        }
      }
    });

    calendarPeriodField.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        showPeriodPopup();
      }
    });

    findViewById(R.id.calendar_cancel).setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        cancelPicker();
      }
    });

    calendarDone.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        onPickerDone();
      }
    });
  }

  private void showPeriodPopup() {
    int width = calendarPeriodField.getWidth();
    if (width <= 0) {
      return;
    }
    periodPopup.setWidth(width);
    periodPopup.show();
  }

  /** Обробляє вибір пункту «Період». */
  private void choosePeriod(SchedulePeriod chosen) {
    if (chosen == SchedulePeriod.CUSTOM) {
      openPicker();
      return;
    }
    if (period == chosen) {
      calendarPeriodField.setText(periodLabel(period));
      return;
    }

    period = chosen;
    pickerOpen = false;
    pickerChoosingEnd = false;
    pickerStart = null;
    pickerEnd = null;
    dayDate = defaultDayDate();
    Storage.saveSchedulePeriod(this, period);

    // Старий розклад належав іншому періоду — видаляємо його одразу.
    clearSavedSchedule();
    renderTab();
    refreshSchedule(false);
  }

  private void openPicker() {
    pickerOpen = true;
    pickerChoosingEnd = false;
    pickerStart = null;
    pickerEnd = null;
    calendarScroll.scrollTo(0, 0);
    renderCalendar();
  }

  private void cancelPicker() {
    pickerOpen = false;
    pickerChoosingEnd = false;
    pickerStart = null;
    pickerEnd = null;
    renderCalendar();
  }

  private void onPickerDateClicked(LocalDate date) {
    if (!pickerOpen) {
      return;
    }
    if (pickerChoosingEnd) {
      if (!CalendarModel.isPickerDateClickable(date, pickerStart, true)) {
        return;
      }
      pickerEnd = date;
    } else {
      pickerStart = date;
      pickerEnd = null;
    }
    renderCalendarPreservingScroll();
  }

  private void onPickerDone() {
    if (!pickerOpen) {
      return;
    }
    if (!pickerChoosingEnd) {
      if (pickerStart == null) {
        return;
      }
      pickerChoosingEnd = true;
      pickerEnd = null;
      renderCalendarPreservingScroll();
      return;
    }
    if (pickerStart == null || pickerEnd == null) {
      return;
    }

    ScheduleRange range = ScheduleRange.of(pickerStart, pickerEnd);
    period = SchedulePeriod.CUSTOM;
    customRange = range;
    if (!range.contains(dayDate)) {
      dayDate = range.start;
    }
    pickerOpen = false;
    pickerChoosingEnd = false;
    pickerStart = null;
    pickerEnd = null;
    Storage.saveSchedulePeriod(this, period);
    Storage.saveCustomScheduleRange(this, range);

    // Новий період починається з чистого аркуша: старий кеш видаляємо.
    clearSavedSchedule();
    renderTab();
    refreshSchedule(false);
  }

  private void clearSavedSchedule() {
    window = Collections.emptyMap();
    Storage.saveScheduleWeek(this, null);
    draving();
  }

  /** Перемальовує календар, не втрачаючи позицію прокрутки пікера. */
  private void renderCalendarPreservingScroll() {
    final int scrollY = calendarScroll.getScrollY();
    renderCalendar();
    calendarScroll.post(new Runnable() {
      @Override
      public void run() {
        calendarScroll.scrollTo(0, scrollY);
      }
    });
  }

  private void renderScheduleStatus() {
    draving();
    profileInfo.setText(statusText);
  }

  /** Порожній стан: лише повідомлення, без кнопки. */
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

    container.addView(empty);
  }

  // ------------------------------------------------------------------
  // День
  // ------------------------------------------------------------------

  /**
   * Горизонтальний свайп по розкладу дня перемикає день у межах
   * завантаженого діапазону: активна сторінка рухається за пальцем,
   * а сусідній день в'їжджає збоку.
   */
  private void setupDayPager() {
    dayPager.setAnimationDuration(QUICK_ANIMATION_MS);
    dayPager.setListener(new DayPager.Listener() {
      @Override
      public boolean hasNeighbor(int direction) {
        return prepareNeighbor(direction);
      }

      @Override
      public void bindPage(DayPager.Page page, int direction) {
        if (preparedNeighborDate == null) {
          return;
        }
        renderDayPage(page, preparedNeighborDate, preparedNeighborWindow);
      }

      @Override
      public void onPageSelected(int direction) {
        if (preparedNeighborDate == null) {
          return;
        }
        dayDate = preparedNeighborDate;
        window = preparedNeighborWindow;
        preparedNeighborDate = null;
        preparedNeighborWindow = Collections.emptyMap();
        scrollDayToTop();
      }
    });
  }

  /**
   * Готує сусідній день для свайпу. Повертає {@code false}, якщо день
   * виходить за межі активного періоду або для нього немає розкладу.
   */
  private boolean prepareNeighbor(int direction) {
    preparedNeighborDate = null;
    preparedNeighborWindow = Collections.emptyMap();

    ScheduleRange range = activeRange();
    LocalDate target;
    if (dayDate.isBefore(range.start)) {
      target = range.start;
    } else if (dayDate.isAfter(range.end)) {
      target = range.end;
    } else {
      target = dayDate.plusDays(direction);
      if (target.isBefore(range.start) || target.isAfter(range.end)) {
        return false;
      }
    }

    Map<LocalDate, Schedule> nextWindow = Storage.loadSchedule3Days(this, target);
    if (!nextWindow.containsKey(target)) {
      return false;
    }

    preparedNeighborDate = target;
    preparedNeighborWindow = nextWindow;
    return true;
  }

  /**
   * Початковий день для вкладки «Розклад». Для власного періоду, який не
   * містить сьогодні, це початок вибраного діапазону.
   */
  private LocalDate defaultDayDate() {
    LocalDate today = LocalDate.now(Constants.UNIVERSITY_ZONE);
    if (period == SchedulePeriod.CUSTOM && customRange != null
        && !customRange.contains(today)) {
      return customRange.start;
    }
    return today;
  }

  private void scrollDayToTop() {
    dayPager.getActive().scroll.scrollTo(0, 0);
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

    LocalTime endsAt = null;
    if (lessons != null) {
      for (Lesson lesson : lessons) {
        if (lesson != null && lesson.endsAt != null) {
          LocalTime end = minuteOf(lesson.endsAt.toLocalTime());
          if (endsAt == null || end.isAfter(endsAt)) {
            endsAt = end;
          }
        }
      }
    }

    TextView time = row.findViewById(R.id.slot_time);
    String timeLabel = TIME_FORMAT.format(startsAt);
    if (endsAt != null) {
      timeLabel += "\n" + TIME_FORMAT.format(endsAt);
    }
    time.setText(timeLabel);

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
      Set<LocalDate> lessonDays, LocalDate today, boolean pickerMode) {
    TextView title = new TextView(this);
    title.setText(DateTimeFormatter.ofPattern("LLLL", currentLocale()).format(month));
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
        row.addView(dayCell(cells.get(i + column), pickerMode));
      }
      container.addView(row);
    }
  }

  private LinearLayout weekdayHeader() {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(0, 0, 0, dp(6));

    for (String weekday : getResources().getStringArray(R.array.weekdays_short)) {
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

  private FrameLayout dayCell(CalendarModel.Cell cell, boolean pickerMode) {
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

    if (pickerMode) {
      boolean selected = date.equals(pickerStart) || date.equals(pickerEnd);
      boolean clickable = CalendarModel.isPickerDateClickable(
          date, pickerStart, pickerChoosingEnd);
      if (selected) {
        day.setBackgroundResource(R.drawable.bg_calendar_day_selected);
        day.setTextColor(getColor(R.color.text_on_button));
      } else if (!clickable) {
        day.setBackgroundResource(R.drawable.bg_calendar_day_inactive);
        day.setTextColor(getColor(R.color.calendar_inactive_text));
      } else {
        day.setBackgroundResource(R.drawable.bg_calendar_day_active);
        day.setTextColor(getColor(R.color.text_on_button));
      }
      if (clickable) {
        day.setOnClickListener(new View.OnClickListener() {
          @Override
          public void onClick(View view) {
            onPickerDateClicked(date);
          }
        });
      }
    } else {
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
    }

    container.addView(day);
    return container;
  }

  /** Відкриває вибраний у календарі день на вкладці «Розклад». */
  private void openDay(LocalDate date) {
    dayDate = date;
    loadWindow(dayDate);
    showTab(Tab.DAY);
    scrollDayToTop();
  }

  // ------------------------------------------------------------------
  // Налаштування
  // ------------------------------------------------------------------

  /** Фарбує системні панелі під тему та вибирає світлі/темні іконки. */
  private void applySystemBarColors() {
    Window window = getWindow();
    if (window == null) {
      return;
    }
    int color = getColor(R.color.screen_bg);
    window.setStatusBarColor(color);
    window.setNavigationBarColor(color);

    View decor = window.getDecorView();
    if (decor == null) {
      return;
    }
    int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    int flags = decor.getSystemUiVisibility();
    if (SettingsStore.getTheme(this) == ThemeMode.LIGHT) {
      flags |= lightFlags;
    } else {
      flags &= ~lightFlags;
    }
    decor.setSystemUiVisibility(flags);
  }

  /** Підключає перемикачі нагадувань, теми та мови до сховища налаштувань. */
  private void setupSettingsControls() {
    final View notificationsToggle = findViewById(R.id.settings_notifications_toggle);
    notificationsToggle.setSelected(SettingsStore.isNotificationsEnabled(this));
    notificationsToggle.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        boolean enabled = !SettingsStore.isNotificationsEnabled(MainActivity.this);
        ReminderReceiver.setNotificationsEnabled(MainActivity.this, enabled);
        notificationsToggle.setSelected(enabled);
        if (enabled) {
          // setNotificationsEnabled уже відновив будильники зі сховища;
          // тепер питаємо дозвіл і попереджаємо про системні обмеження.
          requestNotificationPermission();
          warnIfNotificationsDisabled();
        }
      }
    });

    final View themeToggle = findViewById(R.id.settings_theme_toggle);
    themeToggle.setSelected(SettingsStore.getTheme(this) == ThemeMode.LIGHT);
    themeToggle.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        ThemeMode next = SettingsStore.getTheme(MainActivity.this).toggle();
        SettingsStore.setTheme(MainActivity.this, next);
        themeToggle.setSelected(next == ThemeMode.LIGHT);
        MainActivity.this.recreate();
      }
    });

    final TextView languageButton = findViewById(R.id.settings_language_button);
    updateLanguageButton(languageButton, SettingsStore.getLanguage(this));
    languageButton.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        Language next = SettingsStore.getLanguage(MainActivity.this).toggle();
        SettingsStore.setLanguage(MainActivity.this, next);
        if (SettingsStore.isNotificationsEnabled(MainActivity.this)) {
          // Переплановуємо майбутні нагадування, щоб їхній текст теж
          // відповідав вибраній мові.
          ReminderReceiver.setNotificationsEnabled(MainActivity.this, true);
        }
        // Перестворюємо Activity, щоб усі ресурси інтерфейсу
        // перечиталися новою мовою; стан налаштувань збережеться.
        MainActivity.this.recreate();
      }
    });
  }

  /** Показує на кнопці мови поточний вибір («Укр» або «Eng»). */
  private void updateLanguageButton(TextView button, Language language) {
    button.setText(language == Language.ENGLISH
        ? R.string.language_eng
        : R.string.language_uk);
  }

  // ------------------------------------------------------------------
  // Профіль користувача
  // ------------------------------------------------------------------

  /** Готує перемикач ролі, випадаючі списки та вибір курсу. */
  private void setupProfileForm() {
    roleStudent.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        selectRole(false);
      }
    });
    roleTeacher.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        selectRole(true);
      }
    });

    for (int i = 0; i < courseButtons.length; i++) {
      courseButtons[i] = findViewById(COURSE_VIEW_IDS[i]);
      final int course = i + 1;
      courseButtons[i].setOnClickListener(new View.OnClickListener() {
        @Override
        public void onClick(View view) {
          selectCourse(course);
        }
      });
    }

    for (int i = 0; i < lessonSubgroupButtons.length; i++) {
      lessonSubgroupButtons[i] = findViewById(LESSON_SUBGROUP_VIEW_IDS[i]);
      final int subgroup = i + 1;
      lessonSubgroupButtons[i].setOnClickListener(new View.OnClickListener() {
        @Override
        public void onClick(View view) {
          selectLessonSubgroup(subgroup);
        }
      });
    }

    facultyNames.clear();
    facultyIds.clear();
    for (Map.Entry<String, String> entry : Constants.FACULTIES.entrySet()) {
      facultyIds.add(entry.getKey());
      facultyNames.add(entry.getValue());
    }

    departmentNames.clear();
    departmentNames.addAll(Constants.DEPARTMENTS);

    facultyAdapter = createDropDownAdapter(facultyNames);
    facultyPopup = createDropDown(facultyField, facultyAdapter,
        new DropDownSelection() {
          @Override
          public void onSelected(int position) {
            selectFaculty(position);
          }
        });

    groupAdapter = createDropDownAdapter(groupOptions);
    groupPopup = createDropDown(groupField, groupAdapter,
        new DropDownSelection() {
          @Override
          public void onSelected(int position) {
            selectGroup(position);
          }
        });

    departmentAdapter = createDropDownAdapter(departmentNames);
    departmentPopup = createDropDown(departmentField, departmentAdapter,
        new DropDownSelection() {
          @Override
          public void onSelected(int position) {
            selectDepartment(position);
          }
        });

    teacherAdapter = createDropDownAdapter(teacherOptions);
    teacherPopup = createDropDown(teacherField, teacherAdapter,
        new DropDownSelection() {
          @Override
          public void onSelected(int position) {
            selectTeacher(position);
          }
        });
  }

  /** Колбек вибору пункту у випадаючому списку. */
  private interface DropDownSelection {
    void onSelected(int position);
  }

  private ArrayAdapter<String> createDropDownAdapter(List<String> items) {
    ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
        R.layout.item_faculty_spinner, items);
    adapter.setDropDownViewResource(R.layout.item_faculty_spinner);
    return adapter;
  }

  /** Створює список під полем; порожній або вимкнений список не відкривається. */
  private ListPopupWindow createDropDown(final TextView anchor,
      final ArrayAdapter<String> adapter, final DropDownSelection selection) {
    final ListPopupWindow popup = new ListPopupWindow(this);
    popup.setAdapter(adapter);
    popup.setAnchorView(anchor);
    popup.setModal(true);
    popup.setInputMethodMode(ListPopupWindow.INPUT_METHOD_NOT_NEEDED);
    popup.setDropDownGravity(Gravity.START);
    popup.setVerticalOffset(dp(4));
    popup.setBackgroundDrawable(getDrawable(R.drawable.bg_faculty_popup));
    popup.setOnItemClickListener(new AdapterView.OnItemClickListener() {
      @Override
      public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
        popup.dismiss();
        selection.onSelected(position);
      }
    });
    anchor.setOnClickListener(new View.OnClickListener() {
      @Override
      public void onClick(View view) {
        showDropDown(popup, anchor, adapter);
      }
    });
    return popup;
  }

  /** Показує список під полем; висота — 75% усіх пунктів. */
  private void showDropDown(ListPopupWindow popup, TextView anchor,
      ArrayAdapter<String> adapter) {
    if (!anchor.isEnabled() || adapter.getCount() == 0) {
      return;
    }
    int width = anchor.getWidth();
    if (width <= 0) {
      return;
    }
    popup.setWidth(width);
    popup.setHeight(dropDownHeight(adapter, anchor, width));
    popup.show();
  }

  /** Висота списку — висота перших 75% пунктів, решта прокручується. */
  private int dropDownHeight(ArrayAdapter<String> adapter, TextView anchor, int width) {
    int visible = Math.max(1, Math.round(adapter.getCount() * 0.75f));
    int total = 0;
    int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
    int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
    ViewGroup parent = (ViewGroup) anchor.getParent();
    for (int position = 0; position < visible; position++) {
      View item = adapter.getView(position, null, parent);
      item.measure(widthSpec, heightSpec);
      total += item.getMeasuredHeight();
    }
    return Math.max(1, total);
  }

  /** Виставляє візуально й логічно доступність поля зі списком. */
  private void setFieldEnabled(TextView field, boolean enabled) {
    field.setEnabled(enabled);
    field.setAlpha(enabled ? 1f : 0.5f);
  }

  /** Запам'ятовує вибраний факультет і завантажує його групи. */
  private void selectFaculty(int position) {
    if (position < 0 || position >= facultyNames.size()) {
      return;
    }
    setFacultySelection(position);
    if (facultyPopup != null && facultyPopup.isShowing()) {
      facultyPopup.dismiss();
    }
    loadGroupsForFaculty(facultyNames.get(position), null);
  }

  /** Виставляє факультет за індексом у списку; -1 — показати підказку. */
  private void setFacultySelection(int position) {
    if (position < 0 || position >= facultyNames.size()) {
      facultySelection = -1;
      facultyField.setText(R.string.faculty_placeholder);
      return;
    }
    facultySelection = position;
    facultyField.setText(facultyNames.get(position));
  }

  /** Запам'ятовує вибрану кафедру і завантажує її викладачів. */
  private void selectDepartment(int position) {
    if (position < 0 || position >= departmentNames.size()) {
      return;
    }
    setDepartmentSelection(position);
    if (departmentPopup != null && departmentPopup.isShowing()) {
      departmentPopup.dismiss();
    }
    loadTeachersForDepartment(departmentNames.get(position), null);
  }

  /** Виставляє кафедру за індексом у списку; -1 — показати підказку. */
  private void setDepartmentSelection(int position) {
    if (position < 0 || position >= departmentNames.size()) {
      departmentSelection = -1;
      departmentField.setText(R.string.department_placeholder);
      return;
    }
    departmentSelection = position;
    departmentField.setText(departmentNames.get(position));
  }

  /** Запам'ятовує вибрану групу. */
  private void selectGroup(int position) {
    if (position < 0 || position >= groupOptions.size()) {
      return;
    }
    selectedGroup = groupOptions.get(position);
    groupField.setText(selectedGroup);
  }

  /** Запам'ятовує вибраного викладача. */
  private void selectTeacher(int position) {
    if (position < 0 || position >= teacherOptions.size()) {
      return;
    }
    selectedTeacher = teacherOptions.get(position);
    legacyTeacherName = "";
    teacherField.setText(selectedTeacher);
  }

  /**
   * Завантажує перелік груп із сервера та залишає лише групи вибраного
   * факультету. Весь XML існує тільки локально під час розбору.
   */
  private void loadGroupsForFaculty(final String facultyName, final String groupToSelect) {
    final int requestId = ++groupRequestId;
    final int groupNumberToSelect = GroupSubgroup.subgroupOf(groupToSelect);
    facultyGroups = Collections.emptyList();
    facultyCourseGroups = Collections.emptyList();
    resetGroupNumberSelector();
    groupOptions.clear();
    groupAdapter.notifyDataSetChanged();
    selectedGroup = null;
    groupField.setText(R.string.loading_groups);
    setFieldEnabled(groupField, false);

    new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          String xml = new ObjectListClient().fetchGroups();
          final List<String> groups =
              ObjectListParser.groupsForDepartment(xml, facultyName);
          xml = null;
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              if (requestId != groupRequestId
                  || facultySelection < 0
                  || !facultyName.equals(facultyNames.get(facultySelection))) {
                return;
              }
              facultyGroups = groups;
              selectedGroupNumber = groupNumberToSelect;
              applyCourseFilter(groupToSelect);
            }
          });
        } catch (final RuntimeException e) {
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              if (requestId != groupRequestId) {
                return;
              }
              facultyGroups = Collections.emptyList();
              facultyCourseGroups = Collections.emptyList();
              resetGroupNumberSelector();
              groupOptions.clear();
              groupAdapter.notifyDataSetChanged();
              selectedGroup = null;
              groupField.setText(R.string.groups_load_failed);
              setFieldEnabled(groupField, false);
              toast(getString(R.string.groups_load_failed));
            }
          });
        }
      }
    }, "load-groups").start();
  }

  /**
   * Наповнює список номерів груп і груп відповідно до вибраного курсу. Повний
   * перелік груп факультету залишається лише на час роботи з цим факультетом.
   */
  private void applyCourseFilter(String groupToSelect) {
    groupOptions.clear();
    if (facultyGroups.isEmpty()) {
      facultyCourseGroups = Collections.emptyList();
      resetGroupNumberSelector();
      selectedGroup = null;
      groupAdapter.notifyDataSetChanged();
      groupField.setText(R.string.groups_empty);
      setFieldEnabled(groupField, false);
      return;
    }

    facultyCourseGroups = GroupCourse.filterByCourse(facultyGroups, selectedCourse,
        LocalDate.now(Constants.UNIVERSITY_ZONE));
    syncGroupNumberOptions(GroupSubgroup.availableSubgroups(facultyCourseGroups));
    applyGroupFilter(groupToSelect);
  }

  /**
   * Показує вибір номера групи, лише якщо серед груп курсу є більше одного
   * номера. Якщо залишився тільки один номер — блок ховається.
   */
  private void syncGroupNumberOptions(List<Integer> available) {
    groupNumberRow.removeAllViews();
    groupNumberOptions.clear();
    groupNumberButtons.clear();

    if (available == null || available.size() <= 1) {
      selectedGroupNumber = 0;
      groupNumberSection.setVisibility(View.GONE);
      groupNumberIndicator.hide();
      return;
    }

    groupNumberOptions.addAll(available);
    if (selectedGroupNumber != 0 && !groupNumberOptions.contains(selectedGroupNumber)) {
      selectedGroupNumber = 0;
    }
    groupNumberSection.setVisibility(View.VISIBLE);

    for (int i = 0; i < groupNumberOptions.size(); i++) {
      final int groupNumber = groupNumberOptions.get(i);
      TextView button = (TextView) getLayoutInflater().inflate(
          R.layout.item_subgroup_number, groupNumberRow, false);
      button.setText(String.valueOf(groupNumber));
      button.setSelected(selectedGroupNumber == groupNumber);
      button.setOnClickListener(new View.OnClickListener() {
        @Override
        public void onClick(View view) {
          selectGroupNumber(groupNumber);
        }
      });
      groupNumberRow.addView(button);
      groupNumberButtons.add(button);
    }
    updateGroupNumberSelection(false);
    if (!groupNumberButtons.isEmpty() && groupNumberButtons.get(0).getWidth() == 0) {
      afterNextLayout(groupNumberRow, new Runnable() {
        @Override
        public void run() {
          updateGroupNumberSelection(false);
        }
      });
    }
  }

  /** Ховає та очищає вибір номера групи. */
  private void resetGroupNumberSelector() {
    groupNumberOptions.clear();
    groupNumberButtons.clear();
    groupNumberRow.removeAllViews();
    selectedGroupNumber = 0;
    groupNumberSection.setVisibility(View.GONE);
    groupNumberIndicator.hide();
  }

  /** Вибирає номер групи; повторний клік залишає вибір активним. */
  private void selectGroupNumber(int groupNumber) {
    if (groupNumber <= 0 || selectedGroupNumber == groupNumber) {
      return;
    }
    selectedGroupNumber = groupNumber;
    updateGroupNumberSelection(true);
    applyGroupFilter(selectedGroup);
  }

  /** Підсвічує вибраний номер групи; якщо вибору немає — індикатор ховається. */
  private void updateGroupNumberSelection(boolean animate) {
    for (int i = 0; i < groupNumberButtons.size(); i++) {
      groupNumberButtons.get(i).setSelected(groupNumberOptions.get(i) == selectedGroupNumber);
    }
    int index = groupNumberOptions.indexOf(selectedGroupNumber);
    if (index < 0 || groupNumberSection.getVisibility() != View.VISIBLE) {
      groupNumberIndicator.hide();
      return;
    }
    groupNumberIndicator.moveTo(groupNumberButtons.get(index), animate);
  }

  /** Фільтрує групи курсу за вибраним номером групи та оновлює список груп. */
  private void applyGroupFilter(String groupToSelect) {
    groupOptions.clear();

    if (facultyGroups.isEmpty()) {
      selectedGroup = null;
      groupAdapter.notifyDataSetChanged();
      groupField.setText(R.string.groups_empty);
      setFieldEnabled(groupField, false);
      return;
    }
    if (facultyCourseGroups.isEmpty()) {
      selectedGroup = null;
      groupAdapter.notifyDataSetChanged();
      groupField.setText(R.string.groups_empty_for_course);
      setFieldEnabled(groupField, false);
      return;
    }

    List<String> filtered = GroupSubgroup.filterBySubgroup(
        facultyCourseGroups, selectedGroupNumber);
    groupOptions.addAll(filtered);
    groupAdapter.notifyDataSetChanged();

    if (groupOptions.isEmpty()) {
      selectedGroup = null;
      groupField.setText(R.string.groups_empty_for_course);
      setFieldEnabled(groupField, false);
      return;
    }

    setFieldEnabled(groupField, true);
    if (groupToSelect != null && groupOptions.contains(groupToSelect)) {
      selectedGroup = groupToSelect;
      groupField.setText(groupToSelect);
    } else if (selectedGroup != null && groupOptions.contains(selectedGroup)) {
      groupField.setText(selectedGroup);
    } else {
      selectedGroup = null;
      groupField.setText(R.string.group_placeholder);
    }
  }

  /**
   * Завантажує перелік викладачів із сервера та залишає лише викладачів
   * вибраної кафедри. XML не зберігається після розбору.
   */
  private void loadTeachersForDepartment(final String departmentName,
      final String teacherToSelect) {
    final int requestId = ++teacherRequestId;
    teacherOptions.clear();
    teacherAdapter.notifyDataSetChanged();
    selectedTeacher = null;
    legacyTeacherName = "";
    teacherField.setText(R.string.loading_teachers);
    setFieldEnabled(teacherField, false);

    new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          String xml = new ObjectListClient().fetchTeachers();
          final List<String> teachers =
              ObjectListParser.teachersForDepartment(xml, departmentName);
          xml = null;
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              if (requestId != teacherRequestId
                  || departmentSelection < 0
                  || !departmentName.equals(departmentNames.get(departmentSelection))) {
                return;
              }
              teacherOptions.clear();
              teacherOptions.addAll(teachers);
              teacherAdapter.notifyDataSetChanged();
              if (teacherOptions.isEmpty()) {
                teacherField.setText(R.string.teachers_empty);
                setFieldEnabled(teacherField, false);
                return;
              }
              setFieldEnabled(teacherField, true);
              if (teacherToSelect != null && teacherOptions.contains(teacherToSelect)) {
                selectedTeacher = teacherToSelect;
                teacherField.setText(teacherToSelect);
              } else {
                selectedTeacher = null;
                teacherField.setText(R.string.teacher_placeholder);
              }
            }
          });
        } catch (final RuntimeException e) {
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              if (requestId != teacherRequestId) {
                return;
              }
              teacherOptions.clear();
              teacherAdapter.notifyDataSetChanged();
              selectedTeacher = null;
              teacherField.setText(R.string.teachers_load_failed);
              setFieldEnabled(teacherField, false);
              toast(getString(R.string.teachers_load_failed));
            }
          });
        }
      }
    }, "load-teachers").start();
  }

  /** Закриває всі відкриті випадаючі списки профілю. */
  private void dismissPopups() {
    dismissPopup(facultyPopup);
    dismissPopup(groupPopup);
    dismissPopup(departmentPopup);
    dismissPopup(teacherPopup);
  }

  private static void dismissPopup(ListPopupWindow popup) {
    if (popup != null && popup.isShowing()) {
      popup.dismiss();
    }
  }

  /** Перемикає роль студента або викладача. */
  private void selectRole(boolean teacher) {
    if (teacherSelected == teacher) {
      return;
    }
    teacherSelected = teacher;
    dismissPopups();
    updateRoleFields(true);
  }

  /** Заповнює форму збереженими даними користувача. */
  private void fillProfileForm() {
    teacherSelected = data instanceof Teacher;
    selectedCourse = 0;
    selectedLessonSubgroup = 0;
    selectedGroup = null;
    selectedTeacher = null;
    legacyTeacherName = "";
    facultyGroups = Collections.emptyList();
    facultyCourseGroups = Collections.emptyList();
    resetGroupNumberSelector();
    groupOptions.clear();
    teacherOptions.clear();
    // Нові запити скасовують відповіді попередніх, що ще в дорозі.
    groupRequestId++;
    teacherRequestId++;

    if (teacherSelected) {
      String name = ((Teacher) data).name;
      legacyTeacherName = name == null ? "" : name.trim();
      setFacultySelection(-1);
      setDepartmentSelection(-1);
      groupField.setText(R.string.group_placeholder);
      setFieldEnabled(groupField, false);
      teacherField.setText(legacyTeacherName.isEmpty()
          ? getString(R.string.teacher_placeholder) : legacyTeacherName);
      setFieldEnabled(teacherField, false);
    } else if (data instanceof Student) {
      Student student = (Student) data;
      int index = facultyIds.indexOf(student.faculty == null ? null : student.faculty.trim());
      setFacultySelection(index);
      selectedCourse = parseCourse(student.studyYear);
      selectedLessonSubgroup = student.subgroup;
      setDepartmentSelection(-1);
      teacherField.setText(R.string.teacher_placeholder);
      setFieldEnabled(teacherField, false);
      if (index >= 0) {
        loadGroupsForFaculty(facultyNames.get(index),
            student.group == null ? null : student.group.trim());
      } else {
        groupField.setText(R.string.group_placeholder);
        setFieldEnabled(groupField, false);
      }
    } else {
      setFacultySelection(-1);
      setDepartmentSelection(-1);
      groupField.setText(R.string.group_placeholder);
      setFieldEnabled(groupField, false);
      teacherField.setText(R.string.teacher_placeholder);
      setFieldEnabled(teacherField, false);
    }

    groupAdapter.notifyDataSetChanged();
    teacherAdapter.notifyDataSetChanged();
    updateCourseSelection(false);
    updateLessonSubgroupSelection(false);
    updateRoleFields(false);
  }

  /** Вибирає курс 1–6; повторний клік залишає вибір активним. */
  private void selectCourse(int course) {
    if (course < 1 || course > COURSE_VIEW_IDS.length || selectedCourse == course) {
      return;
    }
    selectedCourse = course;
    updateCourseSelection(true);
    if (!facultyGroups.isEmpty()) {
      applyCourseFilter(selectedGroup);
    }
  }

  /** Підсвічує вибрану цифру курсу; якщо курс не вибрано — жодна не активна. */
  private void updateCourseSelection(boolean animate) {
    for (int i = 0; i < courseButtons.length; i++) {
      courseButtons[i].setSelected(selectedCourse == i + 1);
    }
    if (selectedCourse < 1 || selectedCourse > courseButtons.length) {
      courseIndicator.hide();
      return;
    }
    courseIndicator.moveTo(courseButtons[selectedCourse - 1], animate);
  }

  /** Вибирає навчальну підгрупу 1–2; повторний клік по вибраній знімає вибір. */
  private void selectLessonSubgroup(int subgroup) {
    if (subgroup < 1 || subgroup > LESSON_SUBGROUP_VIEW_IDS.length) {
      return;
    }
    selectedLessonSubgroup = selectedLessonSubgroup == subgroup ? 0 : subgroup;
    updateLessonSubgroupSelection(true);
  }

  /** Підсвічує вибрану підгрупу; якщо вибору немає — індикатор ховається. */
  private void updateLessonSubgroupSelection(boolean animate) {
    for (int i = 0; i < lessonSubgroupButtons.length; i++) {
      lessonSubgroupButtons[i].setSelected(selectedLessonSubgroup == i + 1);
    }
    if (selectedLessonSubgroup < 1
        || selectedLessonSubgroup > lessonSubgroupButtons.length) {
      lessonSubgroupIndicator.hide();
      return;
    }
    lessonSubgroupIndicator.moveTo(
        lessonSubgroupButtons[selectedLessonSubgroup - 1], animate);
  }

  /** Перетворює збережений курс у 1–6; некоректне значення означає «не вибрано». */
  private static int parseCourse(String value) {
    if (value == null) {
      return 0;
    }
    try {
      int course = Integer.parseInt(value.trim());
      return course >= 1 && course <= COURSE_VIEW_IDS.length ? course : 0;
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  /**
   * Показує поля вибраної ролі та підсвічує відповідну половину.
   * Анімована версія використовується для кліків, без анімації — для заповнення.
   */
  private void updateRoleFields(boolean animate) {
    roleStudent.setSelected(!teacherSelected);
    roleTeacher.setSelected(teacherSelected);
    teacherFields.setVisibility(teacherSelected ? View.VISIBLE : View.GONE);
    studentFields.setVisibility(teacherSelected ? View.GONE : View.VISIBLE);
    roleIndicator.moveTo(teacherSelected ? roleTeacher : roleStudent, animate);
  }

  /** Перевіряє форму та зберігає дані користувача. */
  private void saveProfile() {
    final UserData entered;

    if (teacherSelected) {
      String name = selectedTeacher != null ? selectedTeacher : legacyTeacherName;
      name = name == null ? "" : name.trim();
      if (name.isEmpty()) {
        toast(getString(R.string.msg_teacher_required));
        return;
      }
      entered = new Teacher(name);
    } else {
      int position = facultySelection;
      String group = selectedGroup == null ? "" : selectedGroup.trim();

      if (position < 0) {
        toast(getString(R.string.faculty_placeholder));
        return;
      }
      if (selectedCourse == 0) {
        toast(getString(R.string.msg_course_required));
        return;
      }
      if (groupNumberOptions.size() > 1 && selectedGroupNumber == 0) {
        toast(getString(R.string.msg_group_number_required));
        return;
      }
      if (group.isEmpty()) {
        toast(getString(R.string.msg_group_required));
        return;
      }
      entered = new Student(facultyIds.get(position),
          String.valueOf(selectedCourse), group, selectedLessonSubgroup);
    }

    applyUserData(entered);
  }

  /**
   * Зберігає нові дані користувача і перезавантажує розклад.
   *
   * <p>Старий розклад за діапазон і денний розклад належать попереднім даним, тому
   * очищаються: інакше після зміни групи чи ролі можна побачити чужий
   * розклад.</p>
   */
  private void applyUserData(UserData entered) {
    if (entered == null) {
      return;
    }

    data = entered;
    Storage.saveUserData(this, entered.toValues());

    // Нагадування попередніх даних більше не актуальні.
    ReminderReceiver.scheduleReminders(this, null,
        LocalDate.now(Constants.UNIVERSITY_ZONE));
    ReminderReceiver.cancelAfterLessons(this);
    ReminderReceiver.clearDelivered(this);

    window = Collections.emptyMap();
    dayDate = defaultDayDate();
    Storage.clearSchedule(this);

    // Форма вже показує щойно збережені дані, тому не перезаповнюємо її
    // (це скинуло б вибрану кафедру й зайве перезавантажило б списки).
    renderTab();
    toast(getString(R.string.msg_data_saved));
    refreshSchedule(false);
  }

  // ------------------------------------------------------------------
  // Дії
  // ------------------------------------------------------------------

  private void updateSchedule() {
    if (data == null) {
      toast(getString(R.string.user_data_missing));
      return;
    }
    refreshSchedule(false);
  }

  /**
   * Завантажує розклад за активним періодом і зберігає його для UI та
   * нагадувань. Для «Тиждень»/«День» діапазон щоразу рахується від
   * поточної дати, а для «На вибір» використовується збережений діапазон.
   *
   * @param silent {@code true} — не показувати повідомлення про помилку
   *               (фонове оновлення під час відкриття застосунку)
   */
  private void refreshSchedule(final boolean silent) {
    if (data == null) {
      return;
    }

    final UserData requestData = data;
    final ScheduleRange requestRange = activeRange();
    final int requestId = ++scheduleRequestId;
    loading = true;
    startRefreshAnimation();
    draving();
    renderTab();

    new Thread(new Runnable() {
      @Override
      public void run() {
        try {
          final List<Schedule> fetched =
              new RetrieveSchedule().retrieve(requestData, requestRange);
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              if (requestId != scheduleRequestId) {
                // Новіший запит уже запущено: саме він відповідає за loading
                // і анімацію, тож старий результат їх не скидає.
                return;
              }
              if (requestData != data) {
                // Дані змінилися, поки тривав запит — результат уже неактуальний.
                loading = false;
                stopRefreshAnimation();
                refreshSchedule(true);
                return;
              }
              Storage.saveScheduleWeek(MainActivity.this, fetched, requestRange);
              ReminderReceiver.scheduleFromDays(MainActivity.this, fetched,
                  requestRange);
              loadWindow(dayDate);
              loading = false;
              stopRefreshAnimation();
              draving();
              renderTab();
              if (!silent) {
                int days = Storage.countScheduleDays(MainActivity.this);
                toast(getString(days == 1
                    ? R.string.msg_schedule_updated_day
                    : R.string.msg_schedule_updated_days, days));
              }
            }
          });
        } catch (final RuntimeException e) {
          runOnUiThread(new Runnable() {
            @Override
            public void run() {
              if (requestId != scheduleRequestId) {
                // Новіший запит уже запущено: саме він відповідає за loading
                // і анімацію, тож старий результат їх не скидає.
                return;
              }
              loading = false;
              stopRefreshAnimation();
              if (requestData != data) {
                refreshSchedule(true);
                return;
              }
              draving();
              renderTab();
              if (!silent) {
                toast(getString(R.string.msg_schedule_update_failed, e.getMessage()));
              }
            }
          });
        }
      }
    }, "update-schedule").start();
  }

  /** Запускає обертання стрілки оновлення, поки триває запит. */
  private void startRefreshAnimation() {
    if (refreshAnimation != null) {
      refreshAnimation.cancel();
      refreshAnimation = null;
    }
    refreshButton.setEnabled(false);
    refreshAnimation = ObjectAnimator.ofFloat(refreshButton, View.ROTATION, 0f, 360f);
    refreshAnimation.setDuration(900L);
    refreshAnimation.setInterpolator(new LinearInterpolator());
    refreshAnimation.setRepeatCount(ObjectAnimator.INFINITE);
    refreshAnimation.start();
  }

  /** Зупиняє обертання та повертає стрілку в початкове положення. */
  private void stopRefreshAnimation() {
    refreshButton.setEnabled(true);
    if (refreshAnimation != null) {
      refreshAnimation.cancel();
      refreshAnimation = null;
    }
    refreshButton.setRotation(0f);
  }

  @Override
  protected void onDestroy() {
    stopRefreshAnimation();
    dismissPopups();
    if (periodPopup != null && periodPopup.isShowing()) {
      periodPopup.dismiss();
    }
    super.onDestroy();
  }

  // ------------------------------------------------------------------
  // Дрібне
  // ------------------------------------------------------------------

  /** Android 13+ вимагає явного дозволу на показ повідомлень. */
  private void requestNotificationPermission() {
    if (!SettingsStore.isNotificationsEnabled(this)) {
      return;
    }
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
            != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},
          REQUEST_NOTIFICATIONS);
    }
  }

  /** На Android 12 і нижче дозвіл видається в налаштуваннях, а не запитом. */
  private void warnIfNotificationsDisabled() {
    if (!SettingsStore.isNotificationsEnabled(this)) {
      return;
    }
    if (Build.VERSION.SDK_INT >= 33) {
      return;
    }
    NotificationManager manager = (NotificationManager)
        getSystemService(NOTIFICATION_SERVICE);
    if (manager != null && !manager.areNotificationsEnabled()) {
      toast(getString(R.string.msg_notifications_disabled));
    }
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode != REQUEST_NOTIFICATIONS) {
      return;
    }
    boolean granted = grantResults.length > 0
        && grantResults[0] == PackageManager.PERMISSION_GRANTED;
    if (granted) {
      if (SettingsStore.isNotificationsEnabled(this)) {
        // Будильник міг спрацювати, поки дозвіл ще не було видано, тому
        // повторно плануємо нагадування вже з активним дозволом.
        ReminderReceiver.setNotificationsEnabled(this, true);
      }
    } else if (SettingsStore.isNotificationsEnabled(this)) {
      toast(getString(R.string.msg_notifications_disabled));
    }
  }

  private void toast(String text) {
    Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
  }

  private int dp(float value) {
    return Math.round(value * getResources().getDisplayMetrics().density);
  }

  /** @return локаль інтерфейсу відповідно до вибраної мови */
  private Locale currentLocale() {
    return AppLocale.localeFor(SettingsStore.getLanguage(this));
  }

  /** Перша літера велика: {@code субота} → {@code Субота} / {@code monday} → {@code Monday}. */
  private String capitalize(String value) {
    if (value == null || value.isEmpty()) {
      return value;
    }
    return value.substring(0, 1).toUpperCase(currentLocale()) + value.substring(1);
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
    LocalDate parsed = readOptionalDate(value);
    return parsed != null ? parsed : LocalDate.now(Constants.UNIVERSITY_ZONE);
  }

  private static LocalDate readOptionalDate(String value) {
    if (value != null) {
      try {
        return LocalDate.parse(value);
      } catch (RuntimeException ignored) {
        // пошкоджене значення — дата відсутня
      }
    }
    return null;
  }
}
