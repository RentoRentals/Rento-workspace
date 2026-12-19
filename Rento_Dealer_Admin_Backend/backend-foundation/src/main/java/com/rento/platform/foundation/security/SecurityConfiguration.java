package com.rento.platform.foundation.security;

import com.rento.platform.foundation.observability.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;

@Configuration
public class SecurityConfiguration {

    @Bean
    KeycloakRealmRoleConverter keycloakRealmRoleConverter() {
        return new KeycloakRealmRoleConverter();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter(KeycloakRealmRoleConverter roleConverter) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roleConverter);
        return converter;
    }

    @Bean
    FilterRegistrationBean<CorrelationIdFilter> correlationIdFilterRegistration(CorrelationIdFilter filter) {
        FilterRegistrationBean<CorrelationIdFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            CorrelationIdFilter correlationIdFilter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/health", "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/v1/admin", "/api/v1/admin/**").hasAuthority("ROLE_PLATFORM_ADMIN")
                        .requestMatchers("/internal/v1/admin", "/internal/v1/admin/**").hasAuthority("ROLE_PLATFORM_ADMIN")
                        .requestMatchers("/internal/v1/dealer-eligibility/**").hasAuthority("ROLE_DEALER")
                        .requestMatchers("/internal/v1/rentals", "/internal/v1/rentals/**")
                        .hasAuthority("ROLE_BOOKING_SERVICE")
                        .requestMatchers("/internal/v1/payment-obligations", "/internal/v1/payment-obligations/**")
                        .hasAnyAuthority("ROLE_BOOKING_SERVICE", "ROLE_RENTAL_SERVICE")
                        .requestMatchers("/internal/v1/notifications", "/internal/v1/notifications/**")
                        .hasAuthority("ROLE_NOTIFICATION_PUBLISHER")
                        .requestMatchers("/api/v1/dealer/**", "/api/v1/dealers/**",
                                "/api/v1/dealer-applications/me/**", "/api/v1/dealer-applications/me")
                        .hasAuthority("ROLE_DEALER")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint((request, response, exception) ->
                                writeSecurityError(response, 401, "UNAUTHORIZED", "Authentication is required.")))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) ->
                                writeSecurityError(response, 401, "UNAUTHORIZED", "Authentication is required."))
                        .accessDeniedHandler((request, response, exception) ->
                                writeSecurityError(response, 403, "FORBIDDEN", "You are not authorized to perform this action.")));

        http.addFilterBefore(correlationIdFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private void writeSecurityError(HttpServletResponse response, int status, String code, String detail)
            throws IOException {
        String correlationId = response.getHeader(CorrelationIdFilter.HEADER_NAME);
        if (correlationId == null) {
            correlationId = "unknown";
        }
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\""
                + (status == 401 ? "Unauthorized" : "Forbidden")
                + "\",\"status\":" + status
                + ",\"code\":\"" + code
                + "\",\"detail\":\"" + detail
                + "\",\"correlationId\":\"" + correlationId + "\"}");
    }
}
