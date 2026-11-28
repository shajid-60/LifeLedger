package com.lifeledger.auth.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Keeps revoked_tokens small: a revoked token past its expiry is rejected by its signature check anyway. */
@Slf4j
@Component
class RevokedTokenCleanup {

    private final AuthService auth;

    RevokedTokenCleanup(AuthService auth) {
        this.auth = auth;
    }

    @Scheduled(cron = "0 17 * * * *")
    void purge() {
        int removed = auth.purgeExpiredRevocations();
        if (removed > 0) {
            log.info("Removed {} expired revoked-token rows", removed);
        }
    }
}
