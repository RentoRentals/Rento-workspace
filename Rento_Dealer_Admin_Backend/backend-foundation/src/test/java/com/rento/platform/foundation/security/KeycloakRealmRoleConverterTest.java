package com.rento.platform.foundation.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmRoleConverterTest {
    private final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    @Test
    void mapsSupportedKeycloakRealmRolesAndOAuthScopes() {
        Jwt jwt = jwt(Map.of("roles", List.of("DEALER", "PLATFORM_ADMIN", "unrecognized")), "openid profile");

        List<String> authorities = converter.convert(jwt).stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        assertThat(authorities).contains("ROLE_DEALER", "ROLE_PLATFORM_ADMIN", "SCOPE_openid", "SCOPE_profile")
                .doesNotContain("ROLE_unrecognized");
    }

    @Test
    void ignoresMalformedRoleClaims() {
        Jwt jwt = jwt(Map.of("roles", "PLATFORM_ADMIN"), "");

        assertThat(converter.convert(jwt)).isEmpty();
    }

    private Jwt jwt(Map<String, Object> realmAccess, String scope) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject("keycloak-subject")
                .issuer("https://keycloak.example.test/realms/rento-test")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("scope", scope)
                .claim("realm_access", realmAccess)
                .build();
    }
}
