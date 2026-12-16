package com.copyrightsuk.copyright.shared.config;

import com.copyrightsuk.copyright.shared.utility.NotificationSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration
public class NotificationConfiguration {
  @Bean
  @Profile("!prod")
  NotificationSender smtp(JavaMailSender mail, @Value("${copyright.mail.from}") String from) {
    return (to, subject, text) -> {
      var message = new org.springframework.mail.SimpleMailMessage();
      message.setFrom(from);
      message.setTo(to);
      message.setSubject(subject);
      message.setText(text);
      mail.send(message);
    };
  }

  @Bean
  @Profile("prod")
  NotificationSender ses(
      @Value("${copyright.mail.from}") String from,
      @Value("${copyright.storage.region}") String region) {
    var ses =
        software.amazon.awssdk.services.sesv2.SesV2Client.builder()
            .region(software.amazon.awssdk.regions.Region.of(region))
            .build();
    return (to, subject, text) ->
        ses.sendEmail(
            r ->
                r.fromEmailAddress(from)
                    .destination(d -> d.toAddresses(to))
                    .content(
                        c ->
                            c.simple(
                                s ->
                                    s.subject(v -> v.data(subject).charset("UTF-8"))
                                        .body(b -> b.text(t -> t.data(text).charset("UTF-8"))))));
  }
}
