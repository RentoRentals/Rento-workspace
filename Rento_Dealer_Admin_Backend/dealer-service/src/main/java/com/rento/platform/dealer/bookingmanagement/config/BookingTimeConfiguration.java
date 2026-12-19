package com.rento.platform.dealer.bookingmanagement.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class BookingTimeConfiguration {
    @Bean
    Clock bookingClock() {
        return Clock.systemUTC();
    }
}
