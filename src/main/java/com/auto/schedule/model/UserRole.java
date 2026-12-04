package com.auto.schedule.model;

/**
 * Роль користувача, для якого завантажується розклад.
 *
 * <p>Роль зберігається разом з іншими даними користувача, тому після
 * перезапуску застосунку можна відновити правильний тип {@link UserData}
 * і вибрати відповідне джерело розкладу.</p>
 */
public enum UserRole {

  STUDENT("student"),
  TEACHER("teacher");

  private final String value;

  UserRole(String value) {
    this.value = value;
  }

  /** @return значення, яке зберігається у локальному сховищі */
  public String value() {
    return value;
  }

  /**
   * @param value збережене або введене значення ролі
   * @return роль або {@code null}, якщо значення невідоме
   */
  public static UserRole fromValue(String value) {
    if (value == null) {
      return null;
    }
    String normalized = value.trim();
    for (UserRole role : values()) {
      if (role.value.equalsIgnoreCase(normalized)) {
        return role;
      }
    }
    return null;
  }
}
