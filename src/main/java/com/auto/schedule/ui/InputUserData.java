package com.auto.schedule.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import com.auto.schedule.R;
import com.auto.schedule.constants.Constants;
import com.auto.schedule.data.Storage;
import com.auto.schedule.model.Student;
import com.auto.schedule.model.UserData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Введення даних студента (факультет, курс, група) через діалог.
 *
 * <p>Діалог показується в UI-потоці, а {@link #input()} повертає результат
 * синхронно, тому викликати його треба з фонового потоку. Якщо викликати
 * з UI-потоку, {@link #input()} кине {@link IllegalStateException}, щоб
 * застосунок не завис.</p>
 */
public class InputUserData implements Inputinfo<UserData> {

  /** Скільки чекати на відповідь користувача, перш ніж здатися. */
  private static final long WAIT_MINUTES = 5;

  private final Activity activity;

  public InputUserData(Activity activity) {
    this.activity = activity;
  }

  @Override
  public UserData input() {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      throw new IllegalStateException(
          "InputUserData.input() не можна викликати з UI-потоку: діалог його заблокує");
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

    View content = activity.getLayoutInflater().inflate(R.layout.dialog_input_user_data, null);
    final Spinner faculty = content.findViewById(R.id.input_faculty);
    final EditText course = content.findViewById(R.id.input_course);
    final EditText group = content.findViewById(R.id.input_group);

    // Перший пункт — підказка; зберегти без вибору факультету не можна.
    final List<String> facultyIds = new ArrayList<>();
    final List<String> facultyNames = new ArrayList<>();
    facultyIds.add(null);
    facultyNames.add(activity.getString(R.string.faculty_placeholder));
    for (Map.Entry<String, String> entry : Constants.FACULTIES.entrySet()) {
      facultyIds.add(entry.getKey());
      facultyNames.add(entry.getValue());
    }

    ArrayAdapter<String> adapter = new ArrayAdapter<>(
        activity, R.layout.item_faculty_spinner, facultyNames);
    adapter.setDropDownViewResource(R.layout.item_faculty_spinner);
    faculty.setAdapter(adapter);

    UserData current = UserData.fromValues(Storage.loadUserData(activity));
    if (current instanceof Student) {
      Student student = (Student) current;
      int selected = facultyIds.indexOf(student.faculty == null ? null : student.faculty.trim());
      if (selected > 0) {
        faculty.setSelection(selected);
      }
      course.setText(emptyIfNull(student.studyYear));
      group.setText(emptyIfNull(student.group));
    }

    final AlertDialog dialog = new AlertDialog.Builder(activity, R.style.AutoSchedule_DialogTheme)
        .setTitle(R.string.dialog_user_data_title)
        .setView(content)
        .setPositiveButton(R.string.action_save, null)
        .create();

    // Заповнення не скасовується випадковим тапом поза вікном.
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
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTypeface(Typeface.MONOSPACE);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            .setOnClickListener(new View.OnClickListener() {
              @Override
              public void onClick(View view) {
                int position = faculty.getSelectedItemPosition();
                String courseText = course.getText().toString().trim();
                String groupText = group.getText().toString().trim();

                if (position <= 0) {
                  message(activity.getString(R.string.faculty_placeholder));
                  return;
                }
                if (!isValidCourse(courseText)) {
                  message("Курс має бути числом від 1 до 6");
                  return;
                }
                if (groupText.isEmpty()) {
                  message("Вкажіть групу");
                  return;
                }

                result[0] = new Student(facultyIds.get(position), courseText, groupText);
                dialog.dismiss();
              }
            });
      }
    });

    dialog.show();
  }

  /** {@code setText(null)} очищає поле, але краще передавати порожній рядок. */
  private String emptyIfNull(String value) {
    return value == null ? "" : value;
  }

  /** Курс — це рядок за моделлю, але вводити можна лише 1–6. */
  private boolean isValidCourse(String value) {
    try {
      int course = Integer.parseInt(value);
      return course >= 1 && course <= 6;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private void message(String text) {
    Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
  }
}
