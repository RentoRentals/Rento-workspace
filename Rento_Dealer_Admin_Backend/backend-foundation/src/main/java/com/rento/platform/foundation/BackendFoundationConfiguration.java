package com.rento.platform.foundation;

import com.rento.platform.foundation.api.ApiExceptionHandler;
import com.rento.platform.foundation.health.HealthController;
import com.rento.platform.foundation.observability.CorrelationIdFilter;
import com.rento.platform.foundation.security.SecurityConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@Import({ApiExceptionHandler.class, HealthController.class, CorrelationIdFilter.class, SecurityConfiguration.class})
public class BackendFoundationConfiguration {
}
