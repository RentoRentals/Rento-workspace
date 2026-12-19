package com.rento.platform.dealer.rentalmanagement.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class RentalTimeConfiguration {
    @Bean
    Clock rentalClock() {
        return Clock.systemUTC();
    }
}
