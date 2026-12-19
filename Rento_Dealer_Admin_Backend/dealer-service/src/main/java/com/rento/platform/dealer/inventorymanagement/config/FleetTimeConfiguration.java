package com.rento.platform.dealer.inventorymanagement.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class FleetTimeConfiguration {
    @Bean
    Clock fleetClock() {
        return Clock.systemUTC();
    }
}
