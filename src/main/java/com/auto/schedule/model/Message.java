package com.auto.schedule.model;

import java.time.ZonedDateTime;

public class Message {

  /** Стабільний ключ пари, до якої належить нагадування. */
  public String key;

  public String msg;
  public ZonedDateTime time;

  public Message() {
    this(null, null, null);
  }

  public Message(String msg, ZonedDateTime time) {
    this(null, msg, time);
  }

  public Message(String key, String msg, ZonedDateTime time) {
    this.key = key;
    this.msg = msg;
    this.time = time;
  }
}
