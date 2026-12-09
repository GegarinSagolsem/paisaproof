package dev.gegarin.paisaproof.auth;

import dev.gegarin.paisaproof.audit.AuditEvent;
import dev.gegarin.paisaproof.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "[a-z0-9._]{3,32}", message = "3-32 lowercase letters, digits, . or _")
            String username,
            @NotBlank @Size(min = 10, max = 72) String password) {}

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}

    public record TokenResponse(String accessToken, String tokenType, long expiresIn) {}

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final JwtService jwt;
    private final ApplicationEventPublisher events;

    public AuthController(AppUserRepository users, PasswordEncoder passwords, JwtService jwt,
                          ApplicationEventPublisher events) {
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
        this.events = events;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> register(@Valid @RequestBody RegisterRequest req) {
        if (users.existsByUsername(req.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "USERNAME_TAKEN", "username is already taken");
        }
        AppUser user = users.save(new AppUser(req.username(), passwords.encode(req.password()), Role.CUSTOMER));
        events.publishEvent(AuditEvent.of("USER_REGISTERED", user.getId(), Map.of("username", user.getUsername())));
        return Map.of("id", user.getId(), "username", user.getUsername());
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest req) {
        AppUser user = users.findByUsername(req.username())
                .filter(u -> passwords.matches(req.password(), u.getPasswordHash()))
                .orElse(null);
        if (user == null) {
            events.publishEvent(AuditEvent.of("LOGIN_FAILED", null, Map.of("username", req.username())));
            // Same message for unknown user and wrong password, so usernames can't be probed.
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "invalid username or password");
        }
        return new TokenResponse(jwt.issue(user), "Bearer", jwt.ttlSeconds());
    }
}
