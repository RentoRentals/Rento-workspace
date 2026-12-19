package com.rento.platform.admin.usermanagement.controller;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me")
public class CurrentPrincipalController {
    private static final String DEALER_ROLE = "ROLE_DEALER";
    private static final String ADMIN_ROLE = "ROLE_PLATFORM_ADMIN";

    @GetMapping
    PrincipalResponse currentPrincipal(Authentication authentication) {
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.equals(DEALER_ROLE) || authority.equals(ADMIN_ROLE))
                .map(authority -> authority.substring("ROLE_".length()))
                .sorted()
                .toList();
        return new PrincipalResponse(authentication.getName(), roles, List.of(), null, null);
    }

    public record PrincipalResponse(
            String subject,
            List<String> roles,
            List<String> permissions,
            UUID dealerId,
            String applicationStatus) {
    }
}
