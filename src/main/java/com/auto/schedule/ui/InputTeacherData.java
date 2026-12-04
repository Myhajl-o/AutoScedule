package com.auto.schedule.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import com.auto.schedule.R;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Teacher;
import com.auto.schedule.model.UserData;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Введення імені викладача через діалог.
 *
 * <p>Сервер приймає вільний рядок, тому зберігається рівно те, що ввів
 * користувач: «Прізвище Ім'я», «Прізвище* Ім'я» або навіть просто ім'я.</p>
 *
 * <p>{@link #input()} повертає результат синхронно, тому викликати його
 * треба з фонового потоку.</p>
 */
public class InputTeacherData implements Inputinfo<UserData> {

  private static final long WAIT_MINUTES = 5;

  private final Activity activity;

  public InputTeacherData(Activity activity) {
    this.activity = activity;
  }

  @Override
  public UserData input() {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      throw new IllegalStateException(
          "InputTeacherData.input() не можна викликати з UI-потоку: діалог його заблокує");
    }

    final UserData[] result = new UserData[1];
    final CountDownLatch latch = new CountDownLatch(1);

    activity.runOnUiThread(new Runnable() {
      @Override
      public void run() {
        showDialog(result, latch);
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

  private void showDialog(final UserData[] result, final CountDownLatch latch) {
    if (activity.isFinishing()) {
      latch.countDown();
      return;
    }

    View content = activity.getLayoutInflater()
        .inflate(R.layout.dialog_input_teacher_data, null);
    final EditText name = content.findViewById(R.id.input_teacher_name);

    UserData current = UserData.fromValues(Storage.loadUserData(activity));
    if (current instanceof Teacher) {
      name.setText(((Teacher) current).name == null ? "" : ((Teacher) current).name);
    }

    final AlertDialog dialog = new AlertDialog.Builder(activity,
        R.style.AutoSchedule_DialogTheme)
        .setTitle(R.string.dialog_teacher_data_title)
        .setView(content)
        .setPositiveButton(R.string.action_save, null)
        .setNegativeButton(R.string.action_cancel, null)
        .create();

    dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
      @Override
      public void onDismiss(DialogInterface dismissed) {
        latch.countDown();
      }
    });

    dialog.setOnShowListener(new DialogInterface.OnShowListener() {
      @Override
      public void onShow(DialogInterface shown) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTypeface(Typeface.MONOSPACE);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTypeface(Typeface.MONOSPACE);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            .setOnClickListener(new View.OnClickListener() {
              @Override
              public void onClick(View view) {
                String value = name.getText().toString().trim();
                if (value.isEmpty()) {
                  Toast.makeText(activity, R.string.msg_teacher_name_required,
                      Toast.LENGTH_SHORT).show();
                  return;
                }
                result[0] = new Teacher(value);
                dialog.dismiss();
              }
            });
      }
    });

    dialog.show();
  }
}
