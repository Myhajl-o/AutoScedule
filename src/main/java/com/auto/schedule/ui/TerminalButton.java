package com.auto.schedule.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.widget.Button;

import com.auto.schedule.R;

/**
 * Кнопка головного екрана.
 *
 * <p>Фон задається {@code res/drawable/bg_button.xml}, а текст бере колір
 * з ресурсу {@code text_on_button}, щоб він адаптувався до теми.</p>
 */
public class TerminalButton extends Button {

  public TerminalButton(Context context) {
    this(context, null);
  }

  public TerminalButton(Context context, AttributeSet attrs) {
    this(context, attrs, 0);
  }

  public TerminalButton(Context context, AttributeSet attrs, int defStyleAttr) {
    super(context, attrs, defStyleAttr);
    setTypeface(Typeface.MONOSPACE);
    setAllCaps(false);
    setTextColor(getContext().getColor(R.color.text_on_button));
  }
}
