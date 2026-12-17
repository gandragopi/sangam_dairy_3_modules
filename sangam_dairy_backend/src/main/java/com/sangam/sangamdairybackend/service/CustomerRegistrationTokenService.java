package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.EmailOtp;
import com.sangam.sangamdairybackend.repository.EmailOtpRepository;
import com.sangam.sangamdairybackend.util.CustomerOtpSecurityUtil;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
public class CustomerRegistrationTokenService {

    private final EmailOtpRepository repository;

    private final CustomerEmailLockService emailLockService;

    private final CustomerOtpSecurityUtil securityUtil;

    public CustomerRegistrationTokenService(
            EmailOtpRepository repository,
            CustomerEmailLockService emailLockService,
            CustomerOtpSecurityUtil securityUtil) {

        this.repository = repository;
        this.emailLockService = emailLockService;
        this.securityUtil = securityUtil;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void consumeRegistrationToken(
            String requestedEmail,
            UUID challengeId,
            String verificationToken) {

        String email =
                CustomerOtpTransactionService
                        .normalizeEmail(requestedEmail);

        if (challengeId == null
                || verificationToken == null
                || !verificationToken.matches(
                        "[A-Za-z0-9_-]{43}")) {

            throw invalidToken();
        }

        emailLockService.lockEmail(email);

        EmailOtp challenge =
                repository.findChallengeForUpdate(
                        challengeId, email)
                        .orElseThrow(
                                CustomerRegistrationTokenService
                                        ::invalidToken);

        Instant now = Instant.now();

        if (challenge.getInvalidatedAt() != null
                || !challenge.isVerified()
                || challenge.getVerifiedAt() == null
                || challenge.getVerificationTokenHash() == null
                || challenge.getVerificationTokenExpiresAt() == null
                || challenge.getVerificationTokenConsumedAt() != null
                || !now.isBefore(
                        challenge.getVerificationTokenExpiresAt())) {

            throw invalidToken();
        }

        boolean valid =
                securityUtil.matchesVerificationToken(
                        challengeId,
                        email,
                        verificationToken,
                        challenge.getVerificationTokenHash());

        if (!valid) {
            throw invalidToken();
        }

        challenge.setVerificationTokenConsumedAt(now);

        repository.saveAndFlush(challenge);
    }

    private static ResponseStatusException invalidToken() {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Email verification is required or has expired.");
    }
}