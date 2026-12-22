package com.auto.schedule.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.auto.schedule.R;

/**
 * Горизонтальний пагер денного розкладу.
 *
 * <p>Містить дві однакові сторінки. Під час горизонтального свайпу активна
 * сторінка рухається за пальцем, а сусідній день в'їжджає збоку. Після
 * відпускання сторінка або докручується (за 90 мс), або повертається назад.
 * Вертикальний скрол залишається за {@link ScrollView} на сторінці.</p>
 */
public final class DayPager extends FrameLayout {

  /** Частка ширини, після якої відпускання завершує перехід. */
  private static final float COMMIT_FRACTION = 0.3f;

  /** Опір сторінки на межі доступних днів. */
  private static final float EDGE_RESISTANCE = 0.25f;

  private static final long DEFAULT_DURATION_MS = 90L;

  /** Сторінка розкладу та її елементи. */
  public static final class Page {
    public final View root;
    public final TextView weekday;
    public final TextView number;
    public final ScrollView scroll;
    public final LinearLayout container;

    Page(View root) {
      this.root = root;
      this.weekday = root.findViewById(R.id.day_weekday);
      this.number = root.findViewById(R.id.day_number);
      this.scroll = root.findViewById(R.id.day_scroll);
      this.container = root.findViewById(R.id.day_container);
    }
  }

  /** Джерело даних для сусіднього дня. */
  public interface Listener {
    /**
     * @param direction {@code +1} — наступний день (свайп вліво),
     *                  {@code -1} — попередній день (свайп вправо)
     * @return чи є сусідній день у межах завантаженого діапазону
     */
    boolean hasNeighbor(int direction);

    /** Заповнює сторінку сусіднім днем у вказаному напрямку. */
    void bindPage(Page page, int direction);

    /** Викликається після завершення переходу на сусідній день. */
    void onPageSelected(int direction);
  }

  private final Page[] pages = new Page[2];
  private int activeIndex;
  private Listener listener;
  private long durationMs = DEFAULT_DURATION_MS;

  private ValueAnimator animator;
  private VelocityTracker velocityTracker;
  private long lastTrackedTime;
  private boolean tracking;
  private boolean dragging;
  private boolean neighborReady;
  private int dragDirection;
  private float downX;
  private float downY;
  private float currentOffset;
  private int touchSlop;
  private float minFlingVelocity;

  public DayPager(Context context) {
    super(context);
    init(context);
  }

  public DayPager(Context context, AttributeSet attrs) {
    super(context, attrs);
    init(context);
  }

  private void init(Context context) {
    LayoutInflater inflater = LayoutInflater.from(context);
    for (int i = 0; i < pages.length; i++) {
      View root = inflater.inflate(R.layout.view_day_page, this, false);
      pages[i] = new Page(root);
      addView(root);
    }
    pages[0].root.setVisibility(View.VISIBLE);
    pages[1].root.setVisibility(View.INVISIBLE);

    ViewConfiguration config = ViewConfiguration.get(context);
    touchSlop = config.getScaledTouchSlop();
    minFlingVelocity = config.getScaledMinimumFlingVelocity();
  }

  public void setListener(Listener listener) {
    this.listener = listener;
  }

  public void setAnimationDuration(long durationMs) {
    this.durationMs = durationMs;
  }

  /** @return сторінка, яка зараз показує активний день */
  public Page getActive() {
    return pages[activeIndex];
  }

  @Override
  public boolean onInterceptTouchEvent(MotionEvent ev) {
    int action = ev.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) {
      endRunningAnimation();
      downX = ev.getX();
      downY = ev.getY();
      tracking = true;
      dragging = false;
      neighborReady = false;
      resetVelocityTracker();
      velocityTracker = VelocityTracker.obtain();
      track(ev);
      return false;
    }
    if (action == MotionEvent.ACTION_MOVE && tracking) {
      track(ev);
      float dx = ev.getX() - downX;
      float dy = ev.getY() - downY;
      if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
        tracking = false;
        beginDrag(dx > 0 ? -1 : 1);
        return dragging;
      }
      if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
        tracking = false;
        resetVelocityTracker();
      }
      return false;
    }
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      tracking = false;
      if (!dragging) {
        resetVelocityTracker();
      }
      return false;
    }
    return false;
  }

  @Override
  public boolean onTouchEvent(MotionEvent ev) {
    if (!dragging) {
      return handleOwnTouch(ev);
    }
    switch (ev.getActionMasked()) {
      case MotionEvent.ACTION_MOVE:
        track(ev);
        updateDrag(ev.getX() - downX);
        return true;
      case MotionEvent.ACTION_UP:
        track(ev);
        finishDrag(true);
        return true;
      case MotionEvent.ACTION_CANCEL:
        finishDrag(false);
        return true;
      default:
        return true;
    }
  }

  /**
   * Обробляє жест, коли його ціллю став сам пагер (наприклад, палець
   * почав рух поза ScrollView — на дні тижня чи числі).
   */
  private boolean handleOwnTouch(MotionEvent ev) {
    int action = ev.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) {
      endRunningAnimation();
      downX = ev.getX();
      downY = ev.getY();
      tracking = true;
      neighborReady = false;
      resetVelocityTracker();
      velocityTracker = VelocityTracker.obtain();
      track(ev);
      return true;
    }
    if (!tracking) {
      return false;
    }
    if (action == MotionEvent.ACTION_MOVE) {
      track(ev);
      float dx = ev.getX() - downX;
      float dy = ev.getY() - downY;
      if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
        tracking = false;
        beginDrag(dx > 0 ? -1 : 1);
        if (dragging) {
          updateDrag(dx);
          return true;
        }
        return false;
      }
      if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
        tracking = false;
        resetVelocityTracker();
        return false;
      }
      return true;
    }
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      tracking = false;
      resetVelocityTracker();
      return true;
    }
    return false;
  }

  @Override
  protected void onDetachedFromWindow() {
    if (animator != null) {
      ValueAnimator running = animator;
      animator = null;
      running.cancel();
    }
    resetVelocityTracker();
    super.onDetachedFromWindow();
  }

  private void beginDrag(int direction) {
    int width = getWidth();
    if (width <= 0 || listener == null) {
      dragging = false;
      return;
    }
    dragDirection = direction;
    neighborReady = listener.hasNeighbor(direction);
    Page neighbor = pages[1 - activeIndex];
    if (neighborReady) {
      listener.bindPage(neighbor, direction);
      neighbor.root.setTranslationX(direction == 1 ? width : -width);
      neighbor.root.setVisibility(View.VISIBLE);
    } else {
      neighbor.root.setVisibility(View.INVISIBLE);
      neighbor.root.setTranslationX(0f);
    }
    currentOffset = 0f;
    dragging = true;
  }

  private void updateDrag(float dx) {
    int width = getWidth();
    if (width <= 0) {
      return;
    }
    float raw;
    if (dragDirection == 1) {
      raw = Math.min(0f, dx);
    } else {
      raw = Math.max(0f, dx);
    }
    if (!neighborReady) {
      applyOffset(raw * EDGE_RESISTANCE);
    } else {
      applyOffset(Math.max(-width, Math.min(width, raw)));
    }
  }

  private void applyOffset(float offset) {
    currentOffset = offset;
    Page active = pages[activeIndex];
    active.root.setTranslationX(offset);
    if (neighborReady) {
      Page neighbor = pages[1 - activeIndex];
      int width = getWidth();
      neighbor.root.setTranslationX(offset + (dragDirection == 1 ? width : -width));
    }
  }

  private void finishDrag(boolean allowCommit) {
    if (!dragging) {
      return;
    }
    dragging = false;
    tracking = false;
    int width = getWidth();

    float velocityX = 0f;
    if (velocityTracker != null) {
      velocityTracker.computeCurrentVelocity(1000);
      velocityX = velocityTracker.getXVelocity();
    }
    resetVelocityTracker();

    boolean commit = false;
    if (allowCommit && neighborReady && width > 0) {
      boolean fling = dragDirection == 1
          ? velocityX < -minFlingVelocity
          : velocityX > minFlingVelocity;
      boolean farEnough = Math.abs(currentOffset) > width * COMMIT_FRACTION;
      commit = fling || farEnough;
    }

    if (commit) {
      animateOffset(dragDirection == 1 ? -width : width, true);
    } else if (currentOffset == 0f) {
      dragDirection = 0;
      completeTransition(false, 0);
    } else {
      animateOffset(0f, false);
    }
  }

  private void animateOffset(final float end, final boolean commit) {
    final float start = currentOffset;
    final int direction = dragDirection;
    if (animator != null) {
      ValueAnimator old = animator;
      animator = null;
      old.cancel();
    }
    if (Math.abs(end - start) < 0.5f) {
      applyOffset(end);
      completeTransition(commit, direction);
      return;
    }

    animator = ValueAnimator.ofFloat(start, end);
    animator.setDuration(durationMs);
    animator.setInterpolator(new DecelerateInterpolator());
    animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
      @Override
      public void onAnimationUpdate(ValueAnimator animation) {
        applyOffset((float) animation.getAnimatedValue());
      }
    });
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd(Animator animation) {
        if (DayPager.this.animator != animation) {
          return;
        }
        DayPager.this.animator = null;
        completeTransition(commit, direction);
      }
    });
    animator.start();
  }

  private void completeTransition(boolean commit, int direction) {
    Page active = pages[activeIndex];
    Page other = pages[1 - activeIndex];
    if (commit && neighborReady) {
      active.root.setVisibility(View.INVISIBLE);
      active.root.setTranslationX(0f);
      activeIndex = 1 - activeIndex;
      Page next = pages[activeIndex];
      next.root.setTranslationX(0f);
      next.root.setVisibility(View.VISIBLE);
      neighborReady = false;
      currentOffset = 0f;
      dragDirection = 0;
      if (listener != null) {
        listener.onPageSelected(direction);
      }
      return;
    }
    active.root.setTranslationX(0f);
    other.root.setTranslationX(0f);
    other.root.setVisibility(View.INVISIBLE);
    neighborReady = false;
    currentOffset = 0f;
    dragDirection = 0;
  }

  private void endRunningAnimation() {
    if (animator != null) {
      animator.end();
    }
  }

  private void track(MotionEvent ev) {
    if (velocityTracker == null) {
      return;
    }
    long time = ev.getEventTime();
    if (time != lastTrackedTime) {
      velocityTracker.addMovement(ev);
      lastTrackedTime = time;
    }
  }

  private void resetVelocityTracker() {
    if (velocityTracker != null) {
      velocityTracker.recycle();
      velocityTracker = null;
    }
    lastTrackedTime = 0L;
  }
}
