package com.rento.platform.dealer.paymentssettlement.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;

@Configuration
public class PaymentsTimeConfiguration {
    @Bean Clock paymentsClock() { return Clock.systemUTC(); }
}
