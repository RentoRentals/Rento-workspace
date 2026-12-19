package com.rento.platform.dealer;

import com.rento.platform.foundation.BackendFoundationConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(BackendFoundationConfiguration.class)
public class DealerServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(DealerServiceApplication.class, args);
    }
}
