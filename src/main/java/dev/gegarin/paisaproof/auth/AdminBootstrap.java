package dev.gegarin.paisaproof.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first admin from configuration, so no admin password lives in the code or migrations. */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final String username;
    private final String password;

    AdminBootstrap(AppUserRepository users, PasswordEncoder passwords,
                   @Value("${paisaproof.admin.username}") String username,
                   @Value("${paisaproof.admin.password}") String password) {
        this.users = users;
        this.passwords = passwords;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (password.isBlank() || users.existsByUsername(username)) {
            return;
        }
        try {
            users.saveAndFlush(new AppUser(username, passwords.encode(password), Role.ADMIN));
            log.info("Created admin user '{}'", username);
        } catch (DataIntegrityViolationException e) {
            // Several replicas start at once: the unique username constraint lets exactly one create it.
            log.info("Admin user '{}' was created by another instance", username);
        }
    }
}
