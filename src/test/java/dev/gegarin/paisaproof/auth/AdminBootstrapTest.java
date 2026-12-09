package dev.gegarin.paisaproof.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminBootstrapTest {

    AppUserRepository users = mock(AppUserRepository.class);
    PasswordEncoder passwords = mock(PasswordEncoder.class);

    @Test
    void createsTheAdminWhenMissing() {
        new AdminBootstrap(users, passwords, "admin", "secret-password").run(null);

        verify(users).saveAndFlush(any(AppUser.class));
    }

    @Test
    void skipsWhenNoPasswordIsConfigured() {
        new AdminBootstrap(users, passwords, "admin", "").run(null);

        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void anotherReplicaWinningTheRaceDoesNotCrashStartup() {
        // Found deploying 2 replicas to Kubernetes: both saw no admin, both inserted, one pod crashed.
        when(users.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_app_user_username"));

        assertThatCode(() -> new AdminBootstrap(users, passwords, "admin", "secret-password").run(null))
                .doesNotThrowAnyException();
    }
}
