package com.sangam.sangamdairybackend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(
        name = "customer_password_login_attempts",
        schema = "public"
)
public class CustomerPasswordLoginAttempt {

    private static final int MAX_FAILED_ATTEMPTS = 5;

    private static final long WINDOW_SECONDS = 900;

    private static final long LOCKOUT_SECONDS = 900;

    @Id
    @Column(
            name = "customer_id",
            nullable = false,
            length = 255,
            updatable = false
    )
    @JsonIgnore
    private String customerId;

    @Column(name = "failed_attempts", nullable = false)
    @JsonIgnore
    private int failedAttempts;

    @Column(name = "window_started_at")
    @JsonIgnore
    private Instant windowStartedAt;

    @Column(name = "last_failed_at")
    @JsonIgnore
    private Instant lastFailedAt;

    @Column(name = "locked_until")
    @JsonIgnore
    private Instant lockedUntil;

    @Column(name = "updated_at", nullable = false)
    @JsonIgnore
    private Instant updatedAt;

    protected CustomerPasswordLoginAttempt() {
    }

    public CustomerPasswordLoginAttempt(
            String customerId,
            Instant now) {

        if (customerId == null
                || customerId.isBlank()
                || customerId.length() > 255) {

            throw new IllegalArgumentException(
                    "Invalid customer account identifier."
            );
        }

        this.customerId = customerId;

        reset(now);
    }

    public boolean isLocked(Instant now) {

        Instant current = normalizeTime(now);

        return lockedUntil != null
                && current.isBefore(lockedUntil);
    }

    public void recordFailure(Instant now) {

        Instant current = normalizeTime(now);

        if (updatedAt != null
                && current.isBefore(updatedAt)) {

            throw new IllegalArgumentException(
                    "Invalid login attempt timestamp."
            );
        }

        if (isLocked(current)) {

            // Attempts during lockout must not extend it.
            return;
        }

        boolean expiredLock =
                lockedUntil != null
                && !current.isBefore(lockedUntil);

        boolean expiredWindow =
                windowStartedAt == null
                || !current.isBefore(
                        windowStartedAt.plusSeconds(
                                WINDOW_SECONDS
                        )
                );

        if (expiredLock || expiredWindow) {

            reset(current);
        }

        if (failedAttempts == 0) {

            windowStartedAt = current;
        }

        failedAttempts++;

        lastFailedAt = current;

        updatedAt = current;

        if (failedAttempts == MAX_FAILED_ATTEMPTS) {

            lockedUntil = current.plusSeconds(
                    LOCKOUT_SECONDS
            );
        }
    }

    public void reset(Instant now) {

        Instant current = normalizeTime(now);

        if (updatedAt != null
                && current.isBefore(updatedAt)) {

            throw new IllegalArgumentException(
                    "Invalid login attempt timestamp."
            );
        }

        failedAttempts = 0;

        windowStartedAt = null;

        lastFailedAt = null;

        lockedUntil = null;

        updatedAt = current;
    }

    private static Instant normalizeTime(Instant now) {

        if (now == null) {

            throw new IllegalArgumentException(
                    "Login attempt timestamp is required."
            );
        }

        return now.truncatedTo(ChronoUnit.MICROS);
    }

    public String getCustomerId() {

        return customerId;
    }

    public int getFailedAttempts() {

        return failedAttempts;
    }

    public Instant getWindowStartedAt() {

        return windowStartedAt;
    }

    public Instant getLastFailedAt() {

        return lastFailedAt;
    }

    public Instant getLockedUntil() {

        return lockedUntil;
    }

    public Instant getUpdatedAt() {

        return updatedAt;
    }

    @Override
    public String toString() {

        return "CustomerPasswordLoginAttempt[REDACTED]";
    }
}
