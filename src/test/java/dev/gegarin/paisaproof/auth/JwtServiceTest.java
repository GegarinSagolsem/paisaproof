package dev.gegarin.paisaproof.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

class JwtServiceTest {

    static final String SECRET = Base64.getEncoder().encodeToString("unit-test-secret-of-at-least-32-bytes!".getBytes());
    static final String OTHER = Base64.getEncoder().encodeToString("a-different-secret-also-32-bytes-long".getBytes());

    SecurityConfig config = new SecurityConfig(SECRET);
    JwtService service = new JwtService(config.jwtEncoder(), Duration.ofMinutes(5));
    JwtDecoder decoder = config.jwtDecoder();

    @Test
    void issuedTokenCarriesTheUserAndRole() {
        CurrentUser user = CurrentUser.from(decoder.decode(service.issue(user(42L, "asha", Role.ADMIN))));

        assertThat(user.id()).isEqualTo(42L);
        assertThat(user.username()).isEqualTo("asha");
        assertThat(user.isAdmin()).isTrue();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String forged = new JwtService(new SecurityConfig(OTHER).jwtEncoder(), Duration.ofMinutes(5))
                .issue(user(1L, "mallory", Role.ADMIN));

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        // Expired five minutes ago: beyond the decoder's 60-second clock-skew allowance.
        Instant issued = Instant.now().minus(Duration.ofMinutes(65));
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(JwtService.ISSUER).subject("1")
                .issuedAt(issued).expiresAt(issued.plus(Duration.ofHours(1)))
                .claim("username", "asha").claim("roles", List.of("CUSTOMER")).build();
        String expired = config.jwtEncoder().encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        assertThatThrownBy(() -> decoder.decode(expired)).isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedPayloadIsRejected() {
        String[] parts = service.issue(user(1L, "asha", Role.CUSTOMER)).split(java.util.regex.Pattern.quote("."));
        String payload = new String(Base64.getUrlDecoder().decode(parts[1])).replace("CUSTOMER", "ADMIN");
        String tampered = parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes())
                + "." + parts[2];

        assertThatThrownBy(() -> decoder.decode(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretIsRefusedAtStartup() {
        String tooShort = Base64.getEncoder().encodeToString("short".getBytes());

        assertThatThrownBy(() -> new SecurityConfig(tooShort)).isInstanceOf(IllegalStateException.class);
    }

    private static AppUser user(long id, String name, Role role) {
        AppUser u = new AppUser(name, "hash", role);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }
}
