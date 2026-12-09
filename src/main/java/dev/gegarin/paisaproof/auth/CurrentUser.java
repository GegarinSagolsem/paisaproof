package dev.gegarin.paisaproof.auth;

import org.springframework.security.oauth2.jwt.Jwt;

/** The caller, as read from a verified JWT. */
public record CurrentUser(long id, String username, Role role) {

    public boolean isAdmin() { return role == Role.ADMIN; }

    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(
                Long.parseLong(jwt.getSubject()),
                jwt.getClaimAsString("username"),
                Role.valueOf(jwt.getClaimAsStringList("roles").getFirst()));
    }
}
