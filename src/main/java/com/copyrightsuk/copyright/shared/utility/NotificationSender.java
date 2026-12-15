package com.copyrightsuk.copyright.shared.utility;

public interface NotificationSender {
  void send(String recipient, String subject, String text);
}
