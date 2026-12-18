package com.auto.schedule.reminder;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Виконує мережеві оновлення розкладу у фоні.
 *
 * <p>На відміну від {@link android.content.BroadcastReceiver}, job не має
 * жорсткого обмеження часу, тому завантаження розкладу не обривається на
 * півдорозі. Потрібна мережа, а при невдачі job повторюється з backoff
 * (але не більше {@link #MAX_RETRIES} разів).</p>
 */
public class ReminderJobService extends JobService {

  private static final String TAG = "ReminderJobService";

  private static final String PREFS_NAME = "auto_schedule_jobs";
  private static final String KEY_RETRY_PREFIX = "retry_";

  /** Скільки разів повторювати невдалу job. */
  private static final int MAX_RETRIES = 3;

  /** Пауза між повторами. */
  private static final long RETRY_BACKOFF_MS = 15L * 60L * 1000L;

  /** Активні виконання job, щоб onStopJob міг зупинити саме свій потік. */
  private final Map<Integer, JobExecution> activeJobs = new ConcurrentHashMap<>();

  /** Стан одного фонового виконання job. */
  private static final class JobExecution {
    final JobParameters params;
    volatile Thread thread;
    boolean cancelled;

    JobExecution(JobParameters params) {
      this.params = params;
    }
  }

  /** Щоденна перевірка о 7:30. */
  public static final int JOB_DAILY = 1001;

  /** Тиже оновлення після занять. */
  public static final int JOB_SILENT = 1002;

  /** Відновлення після перезавантаження/оновлення/зміни часу. */
  public static final int JOB_BOOT = 1003;

  /**
   * Ставить job у чергу. Повторний виклик з тим самим id замінює попередню
   * job, тому дублікатів не буде.
   *
   * @return {@code true}, якщо job прийнято системою
   */
  public static boolean enqueue(Context context, int jobId) {
    Context app = context.getApplicationContext();
    JobScheduler scheduler = (JobScheduler)
        app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    if (scheduler == null) {
      Log.w(TAG, "JobScheduler недоступний");
      return false;
    }

    JobInfo info = new JobInfo.Builder(jobId,
        new ComponentName(app, ReminderJobService.class))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        .setBackoffCriteria(RETRY_BACKOFF_MS, JobInfo.BACKOFF_POLICY_LINEAR)
        .build();

    int result;
    try {
      result = scheduler.schedule(info);
    } catch (SecurityException e) {
      // Android 14+ може кинути SecurityException, якщо немає
      // ACCESS_NETWORK_STATE. Краще не падати, а просто пропустити job.
      Log.e(TAG, "Немає дозволу на планування job " + jobId, e);
      return false;
    }
    boolean accepted = result == JobScheduler.RESULT_SUCCESS;
    Log.i(TAG, "Job " + jobId + " поставлено: " + accepted);
    return accepted;
  }

  @Override
  public boolean onStartJob(final JobParameters params) {
    final int jobId = params.getJobId();
    final JobExecution execution = new JobExecution(params);
    Log.i(TAG, "Job " + jobId + " почалася");

    JobExecution previous = activeJobs.put(jobId, execution);
    if (previous != null) {
      stopExecution(previous);
    }

    Thread worker = new Thread(new Runnable() {
      @Override
      public void run() {
        boolean success;
        try {
          success = runJob(jobId);
        } catch (RuntimeException e) {
          Log.e(TAG, "Job " + jobId + " впала", e);
          success = false;
        }

        synchronized (execution) {
          if (execution.cancelled || Thread.currentThread().isInterrupted()) {
            Log.i(TAG, "Job " + jobId + " зупинено");
            return;
          }

          if (success) {
            clearRetries(jobId);
          }

          boolean retry = !success && countRetry(jobId);
          Log.i(TAG, "Job " + jobId + (success
              ? " завершена"
              : retry ? " буде повторена" : " остаточно не вдалася"));
          activeJobs.remove(jobId, execution);
          jobFinished(params, retry);
        }
      }
    }, "reminder-job-" + jobId);

    execution.thread = worker;
    worker.start();

    // Робота продовжується у фоні — повідомимо систему пізніше.
    return true;
  }

  @Override
  public boolean onStopJob(JobParameters params) {
    int jobId = params.getJobId();
    JobExecution execution = activeJobs.remove(jobId);
    if (execution != null) {
      stopExecution(execution);
      Log.i(TAG, "Job " + jobId + " зупинено системою");
    }
    // Повертаємо true, щоб система повторила перервану job пізніше.
    return true;
  }

  /** Позначає виконання скасованим і перериває його фоновий потік. */
  private void stopExecution(JobExecution execution) {
    Thread worker;
    synchronized (execution) {
      if (execution.cancelled) {
        return;
      }
      execution.cancelled = true;
      worker = execution.thread;
    }
    if (worker != null) {
      worker.interrupt();
    }
  }

  private boolean runJob(int jobId) {
    switch (jobId) {
      case JOB_DAILY:
        return ReminderReceiver.dailyCheck(this);
      case JOB_SILENT:
        return ReminderReceiver.silentRefresh(this);
      case JOB_BOOT:
        return ReminderReceiver.bootCheck(this);
      default:
        Log.w(TAG, "Невідома job " + jobId);
        return true;
    }
  }

  /** @return {@code true}, якщо ще можна повторити job */
  private boolean countRetry(int jobId) {
    SharedPreferences prefs = prefs();
    String key = KEY_RETRY_PREFIX + jobId;
    int retries = prefs.getInt(key, 0);
    if (retries >= MAX_RETRIES) {
      Log.w(TAG, "Job " + jobId + ": вичерпано спроби повтору");
      prefs.edit().remove(key).apply();
      return false;
    }
    prefs.edit().putInt(key, retries + 1).apply();
    return true;
  }

  private void clearRetries(int jobId) {
    prefs().edit().remove(KEY_RETRY_PREFIX + jobId).apply();
  }

  private SharedPreferences prefs() {
    return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }
}
