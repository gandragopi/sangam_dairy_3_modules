package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.EmailOtp;
import com.sangam.sangamdairybackend.repository.EmailOtpRepository;
import com.sangam.sangamdairybackend.util.CustomerOtpSecurityUtil;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class CustomerOtpTransactionService {

    private static final int MAX_ATTEMPTS = 5;

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final EmailOtpRepository repository;
    private final CustomerEmailLockService emailLockService;
    private final CustomerOtpSecurityUtil securityUtil;

    public CustomerOtpTransactionService(
            EmailOtpRepository repository,
            CustomerEmailLockService emailLockService,
            CustomerOtpSecurityUtil securityUtil) {

        this.repository = repository;
        this.emailLockService = emailLockService;
        this.securityUtil = securityUtil;
    }

    public static String normalizeEmail(String email) {

        if (email == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Email is required.");
        }

        String normalized =
                email.trim().toLowerCase(Locale.ROOT);

        if (normalized.length() > 254
                || !EMAIL_PATTERN.matcher(normalized).matches()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid email address.");
        }

        return normalized;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PreparedOtp prepareOtp(String requestedEmail) {

        String email = normalizeEmail(requestedEmail);

        emailLockService.lockEmail(email);

        Instant instant = Instant.now();

        LocalDateTime now =
                LocalDateTime.ofInstant(
                        instant, ZoneOffset.UTC);

        var previous =
                repository.findFirstByEmailOrderByCreatedAtDescIdDesc(
                        email);

        if (previous.isPresent()
                && previous.get().getCreatedAt()
                .isAfter(now.minusSeconds(60))) {

            throw rateLimit();
        }

        if (repository.countByEmailAndCreatedAtAfter(
                email, now.minusMinutes(15)) >= 3
                || repository.countByEmailAndCreatedAtAfter(
                email, now.minusHours(1)) >= 5) {

            throw rateLimit();
        }

        repository.findCurrentChallengeForUpdate(email)
                .ifPresent(existing -> {

                    existing.setInvalidatedAt(instant);

                    repository.saveAndFlush(existing);
                });

        UUID challengeId = UUID.randomUUID();

        String otp = securityUtil.generateOtp();

        EmailOtp challenge = new EmailOtp();

        challenge.setChallengeId(challengeId);
        challenge.setEmail(email);

        challenge.setOtpHash(
                securityUtil.hashOtp(
                        challengeId, email, otp));

        challenge.setCreatedAt(now);
        challenge.setExpiresAt(now.plusMinutes(5));
        challenge.setAttempts(0);
        challenge.setVerified(false);

        repository.saveAndFlush(challenge);

        return new PreparedOtp(
                challengeId, email, otp);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void invalidateDeliveryFailure(
            String requestedEmail,
            UUID challengeId) {

        String email = normalizeEmail(requestedEmail);

        emailLockService.lockEmail(email);

        repository.findChallengeForUpdate(
                challengeId, email)
                .ifPresent(challenge -> {

                    if (challenge.getInvalidatedAt() == null
                            && challenge
                            .getVerificationTokenConsumedAt() == null) {

                        challenge.setInvalidatedAt(
                                Instant.now());

                        repository.save(challenge);
                    }
                });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public VerificationResult verifyOtp(
            String requestedEmail,
            String otp) {

        String email = normalizeEmail(requestedEmail);

        if (otp == null || !otp.matches("[0-9]{6}")) {

            return VerificationResult.failure(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid 6-digit OTP.");
        }

        emailLockService.lockEmail(email);

        var current =
                repository.findCurrentChallengeForUpdate(email);

        if (current.isEmpty()) {
            return invalidOtp();
        }

        EmailOtp challenge = current.get();

        Instant instant = Instant.now();

        LocalDateTime now =
                LocalDateTime.ofInstant(
                        instant, ZoneOffset.UTC);

        if (challenge.isVerified()
                || challenge.getVerifiedAt() != null
                || !now.isBefore(challenge.getExpiresAt())) {

            return invalidOtp();
        }

        if (challenge.getAttempts() >= MAX_ATTEMPTS) {
            return attemptsExceeded();
        }

        boolean matches = securityUtil.matchesOtp(
                challenge.getChallengeId(),
                email,
                otp,
                challenge.getOtpHash());

        if (!matches) {

            challenge.setAttempts(
                    challenge.getAttempts() + 1);

            repository.saveAndFlush(challenge);

            if (challenge.getAttempts() >= MAX_ATTEMPTS) {
                return attemptsExceeded();
            }

            return invalidOtp();
        }

        String token =
                securityUtil.generateVerificationToken();

        challenge.setVerified(true);
        challenge.setVerifiedAt(instant);

        challenge.setVerificationTokenHash(
                securityUtil.hashVerificationToken(
                        challenge.getChallengeId(),
                        email,
                        token));

        challenge.setVerificationTokenExpiresAt(
                instant.plusSeconds(600));

        repository.saveAndFlush(challenge);

        return new VerificationResult(
                HttpStatus.OK,
                "Email OTP verified successfully.",
                challenge.getChallengeId(),
                token);
    }

    private static ResponseStatusException rateLimit() {

        return new ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS,
                "Too many OTP requests. Please try again later.");
    }

    private static VerificationResult invalidOtp() {

        return VerificationResult.failure(
                HttpStatus.UNAUTHORIZED,
                "OTP is invalid or expired.");
    }

    private static VerificationResult attemptsExceeded() {

        return VerificationResult.failure(
                HttpStatus.TOO_MANY_REQUESTS,
                "Too many incorrect attempts. Request a new OTP.");
    }

    public record PreparedOtp(
            UUID challengeId,
            String email,
            String otp) {

        @Override
        public String toString() {
            return "PreparedOtp[REDACTED]";
        }
    }

    public record VerificationResult(
            HttpStatus status,
            String message,
            UUID challengeId,
            String verificationToken) {

        public static VerificationResult failure(
                HttpStatus status,
                String message) {

            return new VerificationResult(
                    status, message, null, null);
        }

        public boolean successful() {
            return status == HttpStatus.OK;
        }

        @Override
        public String toString() {
            return "VerificationResult[status=" + status + "]";
        }
    }
}