package com.auto.schedule.data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Визначає курс навчання за назвою групи.
 *
 * <p>У назвах груп «ПС-Розкладу» рік вступу закодовано двома цифрами
 * після дефіса: {@code ІП-23-1} вступила у 2023 році. Для бакалаврських
 * груп курс рахується від початку навчального року (1 вересня), а
 * магістерські групи (префікс перед роком закінчується на {@code м} або
 * {@code мз}) посідають курси 5–6.</p>
 */
public final class GroupCourse {

  /** Дві останні цифри року вступу: {@code -23-1}, {@code -25} тощо. */
  private static final Pattern ADMISSION_YEAR = Pattern.compile("-(\\d{2})(?:-|$)");

  private static final int BACHELOR_COURSES = 4;
  private static final int MAX_COURSE = 6;

  private GroupCourse() {
    // утилітарний клас
  }

  /**
   * Обчислює курс групи на вказану дату.
   *
   * @param groupName назва групи
   * @param date      дата, для якої визначається навчальний рік
   * @return курс 1–6 або {@code 0}, якщо рік у назві відсутній чи курс
   *         поза межами 1–6
   */
  public static int courseOf(String groupName, LocalDate date) {
    if (groupName == null || date == null) {
      return 0;
    }
    String name = groupName.trim();
    Matcher matcher = ADMISSION_YEAR.matcher(name);
    if (!matcher.find()) {
      return 0;
    }

    int admissionYear = 2000 + Integer.parseInt(matcher.group(1));
    int studyYear = academicYearStart(date) - admissionYear + 1;
    if (studyYear < 1) {
      return 0;
    }

    String prefix = name.substring(0, matcher.start());
    boolean master = prefix.endsWith("м") || prefix.endsWith("мз");
    int course = master ? BACHELOR_COURSES + studyYear : studyYear;
    return course >= 1 && course <= MAX_COURSE ? course : 0;
  }

  /**
   * Залишає групи вказаного курсу. Якщо курс не вибрано ({@code 0}),
   * повертаються всі групи.
   *
   * @param groups назви груп
   * @param course курс 1–6 або {@code 0}
   * @param date   дата для визначення навчального року
   * @return відфільтрований список у вихідному порядку
   */
  public static List<String> filterByCourse(List<String> groups, int course, LocalDate date) {
    List<String> filtered = new ArrayList<>();
    if (groups == null) {
      return filtered;
    }
    if (course < 1 || course > MAX_COURSE) {
      filtered.addAll(groups);
      return filtered;
    }
    for (String group : groups) {
      if (courseOf(group, date) == course) {
        filtered.add(group);
      }
    }
    return filtered;
  }

  /** Навчальний рік починається 1 вересня. */
  static int academicYearStart(LocalDate date) {
    int year = date.getYear();
    return date.getMonthValue() >= 9 ? year : year - 1;
  }
}
