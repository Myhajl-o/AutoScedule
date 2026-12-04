package com.auto.schedule.model;

import java.time.ZonedDateTime;

public class Message {

  public String msg;
  public ZonedDateTime time;

  public Message() {
    this(null, null);
  }

  public Message(String msg, ZonedDateTime time) {
    this.msg = msg;
    this.time = time;
  }
}
