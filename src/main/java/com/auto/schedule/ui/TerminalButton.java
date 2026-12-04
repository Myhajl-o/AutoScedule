package com.auto.schedule.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.widget.Button;

/**
 * Кнопка головного екрана.
 *
 * <p>Фон задається {@code res/drawable/bg_button.xml}, а текст має колір
 * {@code #000000} згідно з кольоровою гамою застосунку.</p>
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
    setTextColor(Color.BLACK);
  }
}
