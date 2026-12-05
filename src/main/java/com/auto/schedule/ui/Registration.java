package com.auto.schedule.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Looper;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.Toast;

import com.auto.schedule.R;
import com.auto.schedule.model.UserData;
import com.auto.schedule.model.UserRole;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Первинна реєстрація користувача.
 *
 * <p>Спочатку користувач вибирає роль — студент або викладач — і натискає
 * «Продовжити». Після цього відкривається форма з полями, що відповідають
 * вибраній ролі. Реєстрація показується лише тоді, коли в сховищі ще
 * немає даних користувача.</p>
 *
 * <p>{@link #regist()} повертає результат синхронно, тому його треба
 * викликати з фонового потоку.</p>
 */
public class Registration implements Inputinfo<UserData> {

  private static final long WAIT_MINUTES = 5;

  private final Activity activity;

  public Registration(Activity activity) {
    this.activity = activity;
  }

  @Override
  public UserData input() {
    return regist();
  }

  /**
   * Показує реєстрацію і повертає заповнені дані.
   *
   * @return дані користувача або {@code null}, якщо реєстрацію скасовано
   */
  public UserData regist() {
    return regist(null, R.string.dialog_registration_title);
  }

  /**
   * Показує зміну ролі з уже вибраним поточним статусом.
   *
   * <p>Використовується кнопкою «Змінити статус» у профілі: користувач
   * бачить свою поточну роль, може вибрати іншу й одразу заповнити
   * відповідні поля.</p>
   *
   * @param preselected поточна роль або {@code null}, якщо даних ще немає
   * @return нові дані користувача або {@code null}, якщо зміну скасовано
   */
  public UserData regist(UserRole preselected) {
    return regist(preselected, R.string.dialog_change_status_title);
  }

  private UserData regist(UserRole preselected, int titleRes) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      throw new IllegalStateException(
          "Registration.regist() не можна викликати з UI-потоку: діалог його заблокує");
    }

    UserRole role = chooseRole(preselected, titleRes);
    if (role == null) {
      return null;
    }

    if (role == UserRole.STUDENT) {
      return new InputUserData(activity).input();
    }
    return new InputTeacherData(activity).input();
  }

  /** Перший крок: вибір ролі. */
  private UserRole chooseRole(UserRole preselected, int titleRes) {
    final UserRole[] result = new UserRole[1];
    final CountDownLatch latch = new CountDownLatch(1);

    activity.runOnUiThread(new Runnable() {
      @Override
      public void run() {
        showRoleDialog(result, latch, preselected, titleRes);
      }
    });

    try {
      if (!latch.await(WAIT_MINUTES, TimeUnit.MINUTES)) {
        return null;
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    }
    return result[0];
  }

  private void showRoleDialog(final UserRole[] result, final CountDownLatch latch,
      UserRole preselected, int titleRes) {
    if (activity.isFinishing()) {
      latch.countDown();
      return;
    }

    View content = activity.getLayoutInflater()
        .inflate(R.layout.dialog_registration_role, null);
    final RadioGroup roles = content.findViewById(R.id.role_group);

    if (preselected == UserRole.STUDENT) {
      roles.check(R.id.role_student);
    } else if (preselected == UserRole.TEACHER) {
      roles.check(R.id.role_teacher);
    }

    final AlertDialog dialog = new AlertDialog.Builder(activity,
        R.style.AutoSchedule_DialogTheme)
        .setTitle(titleRes)
        .setView(content)
        .setPositiveButton(R.string.action_next, null)
        .create();

    // Реєстрацію не можна закрити випадковим тапом поза вікном.
    dialog.setCanceledOnTouchOutside(false);

    dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
      @Override
      public void onDismiss(DialogInterface dismissed) {
        latch.countDown();
      }
    });

    dialog.setOnShowListener(new DialogInterface.OnShowListener() {
      @Override
      public void onShow(DialogInterface shown) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            .setOnClickListener(new View.OnClickListener() {
              @Override
              public void onClick(View view) {
                int checked = roles.getCheckedRadioButtonId();
                if (checked == R.id.role_student) {
                  result[0] = UserRole.STUDENT;
                } else if (checked == R.id.role_teacher) {
                  result[0] = UserRole.TEACHER;
                } else {
                  Toast.makeText(activity, R.string.msg_choose_role,
                      Toast.LENGTH_SHORT).show();
                  return;
                }
                dialog.dismiss();
              }
            });
      }
    });

    dialog.show();
  }
}
