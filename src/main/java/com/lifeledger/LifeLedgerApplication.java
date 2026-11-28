package com.lifeledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Users log in with JWTs (see {@code auth.security.SecurityConfig}), so Spring Boot's default
 * in-memory user with a generated password is switched off.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
public class LifeLedgerApplication {

    public static void main(String[] args) {
        SpringApplication.run(LifeLedgerApplication.class, args);
    }
}
