package com.rento.platform.foundation.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Maps Keycloak realm roles to Spring authorities and retains standard OAuth scopes. */
public final class KeycloakRealmRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {
    private static final Set<String> SUPPORTED_ROLES = Set.of("DEALER", "PLATFORM_ADMIN");
    private final JwtGrantedAuthoritiesConverter scopeConverter = new JwtGrantedAuthoritiesConverter();

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        Collection<GrantedAuthority> scopes = scopeConverter.convert(jwt);
        if (scopes != null) {
            authorities.addAll(scopes);
        }

        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess == null) {
            return List.copyOf(authorities);
        }
        Object roleClaim = realmAccess.get("roles");
        if (!(roleClaim instanceof Collection<?> roles)) {
            return List.copyOf(authorities);
        }
        roles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(SUPPORTED_ROLES::contains)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .forEach(authorities::add);
        return List.copyOf(authorities);
    }
}
