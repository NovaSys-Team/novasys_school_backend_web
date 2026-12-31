package com.novasys.school.auth.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Deletes refresh tokens that expired long ago, so the table does not grow for ever. One row is
 * added per sign-in and one per refresh, so an active parent adds a row a day.
 *
 * <p>Rows are kept for {@code novasys.jwt.refresh-token-retention} past their expiry, which leaves
 * a short trail for working out what happened after a suspected token theft. Deleting an expired
 * row is safe on its own: an expired token is refused whether or not its row still exists.
 *
 * <p>Needs {@code @EnableScheduling} on the application class.
 */
@Slf4j
@Component
public class RefreshTokenCleanup {

    private final RefreshTokenService refreshTokenService;
    private final Duration retention;

    public RefreshTokenCleanup(RefreshTokenService refreshTokenService,
                               @Value("${novasys.jwt.refresh-token-retention:30d}") Duration retention) {
        this.refreshTokenService = refreshTokenService;
        this.retention = retention;
    }

    /** Runs at 03:30 every day, a quiet hour for a school transport app. */
    @Scheduled(cron = "${novasys.jwt.refresh-token-cleanup-cron:0 30 3 * * *}")
    public void deleteLongExpiredTokens() {
        int deleted = refreshTokenService.deleteExpiredBefore(Instant.now().minus(retention));
        if (deleted > 0) {
            log.info("Deleted {} refresh token(s) that expired more than {} days ago.",
                    deleted, retention.toDays());
        }
    }
}
