package com.rento.platform.dealer.notificationmanagement.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;

@Configuration
public class NotificationTimeConfiguration {
    @Bean Clock notificationClock() { return Clock.systemUTC(); }
}
