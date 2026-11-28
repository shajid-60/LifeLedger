package com.lifeledger.user.service;

import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;

/**
 * Creates the first ADMIN account at startup when {@code ADMIN_EMAIL} and {@code ADMIN_PASSWORD}
 * are set and no account with that email exists. Needed in production, where the demo seed
 * (which contains admin@lifeledger.dev) is not loaded. Does nothing when the variables are empty.
 */
@Slf4j
@Component
class AdminBootstrap implements ApplicationRunner {

    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    AdminBootstrap(UserRepository users, UserService userService, PasswordEncoder passwordEncoder,
                   @Value("${lifeledger.admin.email:}") String email,
                   @Value("${lifeledger.admin.password:}") String password) {
        this.users = users;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            return;
        }
        String normalised = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(normalised)) {
            return;
        }
        if (password.length() < 8) {
            log.warn("ADMIN_PASSWORD is shorter than 8 characters; the admin account was not created");
            return;
        }
        users.save(new User("Administrator", normalised, passwordEncoder.encode(password),
                userService.role(RoleName.ADMIN)));
        log.info("Created the initial admin account {}", normalised);
    }
}
