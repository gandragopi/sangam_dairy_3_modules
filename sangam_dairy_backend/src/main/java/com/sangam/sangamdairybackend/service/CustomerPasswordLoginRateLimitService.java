package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.CustomerPasswordLoginAttempt;
import com.sangam.sangamdairybackend.repository.CustomerPasswordLoginAttemptRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class CustomerPasswordLoginRateLimitService {

    private final CustomerPasswordLoginAttemptRepository attemptRepository;

    private final CustomerAccountSecurityService accountSecurityService;

    @PersistenceContext
    private EntityManager entityManager;

    public CustomerPasswordLoginRateLimitService(
            CustomerPasswordLoginAttemptRepository attemptRepository,
            CustomerAccountSecurityService accountSecurityService) {

        this.attemptRepository = attemptRepository;
        this.accountSecurityService = accountSecurityService;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean isLocked(String customerId) {

        accountSecurityService.lockAccount(customerId);

        return attemptRepository
                .findAttemptForUpdate(customerId)
                .map(attempt -> {

                    entityManager.refresh(
                            attempt,
                            LockModeType.PESSIMISTIC_WRITE
                    );

                    return attempt.isLocked(
                            effectiveTime(attempt)
                    );
                })
                .orElse(false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFailure(String customerId) {

        accountSecurityService.lockAccount(customerId);

        CustomerPasswordLoginAttempt attempt =
                attemptRepository
                        .findAttemptForUpdate(customerId)
                        .map(existing -> {

                            entityManager.refresh(
                                    existing,
                                    LockModeType.PESSIMISTIC_WRITE
                            );

                            return existing;
                        })
                        .orElseGet(() ->
                                new CustomerPasswordLoginAttempt(
                                        customerId,
                                        currentTime()
                                )
                        );

        Instant now = effectiveTime(attempt);

        if (attempt.isLocked(now)) {

            return;
        }

        attempt.recordFailure(now);

        attemptRepository.saveAndFlush(attempt);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void resetFailures(String customerId) {

        accountSecurityService.lockAccount(customerId);

        attemptRepository
                .findAttemptForUpdate(customerId)
                .ifPresent(attempt -> {

                    entityManager.refresh(
                            attempt,
                            LockModeType.PESSIMISTIC_WRITE
                    );

                    attempt.reset(
                            effectiveTime(attempt)
                    );

                    attemptRepository.saveAndFlush(attempt);
                });
    }

    private static Instant effectiveTime(
            CustomerPasswordLoginAttempt attempt) {

        Instant now = currentTime();

        Instant updatedAt = attempt.getUpdatedAt();

        if (updatedAt != null
                && updatedAt.isAfter(now)) {

            return updatedAt;
        }

        return now;
    }

    private static Instant currentTime() {

        return Instant.now()
                .truncatedTo(ChronoUnit.MICROS);
    }
}
