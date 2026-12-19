package com.auto.schedule.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Визначає підгрупу за назвою групи та фільтрує групи за підгрупою.
 *
 * <p>У назві виду {@code ІП-25-1} остання цифра після року вступу — це
 * номер підгрупи. Літери після неї (наприклад, {@code ІП-25-1К})
 * ігноруються: така група належить до тієї самої підгрупи, що й без
 * літери. Якщо явної підгрупи в назві немає, група вважається першою
 * (єдиною) підгрупою.</p>
 */
public final class GroupSubgroup {

  /** Рік вступу та номер підгрупи: {@code -25-1} або {@code -25-1К}. */
  private static final Pattern SUBGROUP = Pattern.compile(
      "-(\\d{2})-(\\d+)[^0-9]*$");

  private GroupSubgroup() {
    // утилітарний клас
  }

  /**
   * Витягує номер підгрупи з назви групи.
   *
   * @param groupName назва групи
   * @return номер підгрупи (від 1) або {@code 0}, якщо назва порожня
   */
  public static int subgroupOf(String groupName) {
    if (groupName == null || groupName.trim().isEmpty()) {
      return 0;
    }
    Matcher matcher = SUBGROUP.matcher(groupName.trim());
    if (!matcher.find()) {
      // Групи без явної підгрупи (наприклад, А-C1-25, Д-24, ПТМСз-26-К)
      // мають лише одну підгрупу — першу.
      return 1;
    }
    try {
      int subgroup = Integer.parseInt(matcher.group(2));
      return subgroup >= 1 ? subgroup : 1;
    } catch (NumberFormatException e) {
      return 1;
    }
  }

  /**
   * Повертає відсортований перелік підгруп, які зустрічаються в списку.
   *
   * @param groups назви груп; може бути {@code null}
   * @return унікальні номери підгруп за зростанням
   */
  public static List<Integer> availableSubgroups(List<String> groups) {
    TreeSet<Integer> result = new TreeSet<>();
    if (groups != null) {
      for (String group : groups) {
        int subgroup = subgroupOf(group);
        if (subgroup > 0) {
          result.add(subgroup);
        }
      }
    }
    return Collections.unmodifiableList(new ArrayList<>(result));
  }

  /**
   * Залишає групи вибраної підгрупи.
   *
   * @param groups   назви груп; може бути {@code null}
   * @param subgroup номер підгрупи; {@code <= 0} — без фільтра
   * @return відфільтрований список у вихідному порядку
   */
  public static List<String> filterBySubgroup(List<String> groups, int subgroup) {
    List<String> result = new ArrayList<>();
    if (groups == null) {
      return result;
    }
    if (subgroup <= 0) {
      result.addAll(groups);
      return result;
    }
    for (String group : groups) {
      if (subgroupOf(group) == subgroup) {
        result.add(group);
      }
    }
    return result;
  }
}
