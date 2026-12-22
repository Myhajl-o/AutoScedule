package com.auto.schedule.ui;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

/**
 * Рухома підсвітка вибраного елемента.
 *
 * <p>Один {@link View} плавно переїжджає під вибрану кнопку та змінює
 * ширину. Використовується для нижньої навігації, перемикача ролі,
 * курсів, номера групи та навчальної підгрупи, щоб усі підсвітки
 * рухалися однаково.</p>
 */
public final class SlidingIndicator {

  private final View indicator;
  private final long durationMs;
  private ValueAnimator animator;

  /**
   * @param indicator  View, який виконує роль підсвітки
   * @param durationMs тривалість переїзду в мілісекундах
   */
  public SlidingIndicator(View indicator, long durationMs) {
    this.indicator = indicator;
    this.durationMs = durationMs;
  }

  /**
   * Пересуває підсвітку під {@code target}.
   *
   * <p>Якщо розміри кнопки ще невідомі (перший layout), виклик нічого не
   * робить: позицію треба виставити після розмітки.</p>
   *
   * @param target  кнопка, під якою треба показати підсвітку
   * @param animate {@code false} — поставити одразу без анімації
   */
  public void moveTo(final View target, boolean animate) {
    if (target == null || target.getWidth() == 0) {
      return;
    }
    indicator.setVisibility(View.VISIBLE);

    final int targetLeft = target.getLeft();
    final int targetWidth = target.getWidth();
    if (!animate || indicator.getWidth() == 0) {
      setBounds(targetLeft, targetWidth);
      return;
    }

    final int startLeft = Math.round(indicator.getTranslationX());
    final int startWidth = indicator.getWidth();
    if (startLeft == targetLeft && startWidth == targetWidth) {
      return;
    }

    if (animator != null) {
      animator.cancel();
    }
    animator = ValueAnimator.ofFloat(0f, 1f);
    animator.setDuration(durationMs);
    animator.setInterpolator(new DecelerateInterpolator());
    animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
      @Override
      public void onAnimationUpdate(ValueAnimator animation) {
        float fraction = (float) animation.getAnimatedValue();
        setBounds(
            Math.round(startLeft + (targetLeft - startLeft) * fraction),
            Math.round(startWidth + (targetWidth - startWidth) * fraction));
      }
    });
    animator.start();
  }

  /** Ховає підсвітку, коли жоден елемент не вибрано. */
  public void hide() {
    if (animator != null) {
      animator.cancel();
    }
    setBounds(0, 0);
    indicator.setVisibility(View.GONE);
  }

  /** Виставляє позицію та ширину підсвітки без зміни її вигляду. */
  private void setBounds(int left, int width) {
    ViewGroup.LayoutParams params = indicator.getLayoutParams();
    if (params.width != width) {
      params.width = width;
      indicator.setLayoutParams(params);
    }
    indicator.setTranslationX(left);
  }
}
