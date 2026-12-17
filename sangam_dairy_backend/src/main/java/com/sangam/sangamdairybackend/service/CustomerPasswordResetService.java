package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class CustomerPasswordResetService {

    private final CustomerAuthOtpTransactionService otpService;

    private final CustomerPasswordSecurityService passwordSecurityService;

    private final CustomerPasswordLoginRateLimitService rateLimitService;

    private final CustomerAccountSecurityService accountSecurityService;

    public CustomerPasswordResetService(
            CustomerAuthOtpTransactionService otpService,
            CustomerPasswordSecurityService passwordSecurityService,
            CustomerPasswordLoginRateLimitService rateLimitService,
            CustomerAccountSecurityService accountSecurityService) {

        this.otpService = otpService;
        this.passwordSecurityService = passwordSecurityService;
        this.rateLimitService = rateLimitService;
        this.accountSecurityService = accountSecurityService;
    }

    @Transactional
    public PasswordResetResult resetPassword(
            PasswordResetRequest request) {

        validateRequest(request);

        passwordSecurityService.validateNewPassword(
                request.newPassword()
        );

        if (!request.newPassword().equals(
                request.confirmPassword())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "New password and confirm password must match."
            );
        }

        String destination =
                CustomerAuthOtpLockService.normalizeDestination(
                        request.channel(),
                        request.destination()
                );

        String encodedPassword =
                passwordSecurityService.encodeNewPassword(
                        request.newPassword()
                );

        CustomerAuthOtpTransactionService.ConsumedVerification
                verification =
                otpService.consumeVerificationToken(
                        request.challengeId(),
                        request.channel(),
                        CustomerOtpPurpose.PASSWORD_RESET,
                        destination,
                        request.verificationToken()
                );

        String customerId = verification.customerId();

        if (customerId == null || customerId.isBlank()) {

            throw invalidVerificationToken();
        }

        // Reset login failures before changing the account.
        // The rate limiter refreshes the locked customer entity.

        rateLimitService.resetFailures(customerId);

        // Update the password, record the password change time,
        // increment token version and invalidate outstanding
        // account authentication challenges.

        accountSecurityService.recordPasswordChange(
                customerId,
                encodedPassword
        );

        return new PasswordResetResult(
                true,
                "Password reset successful. Please log in again."
        );
    }

    private static void validateRequest(
            PasswordResetRequest request) {

        if (request == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password reset request is required."
            );
        }

        if (request.channel() == null
                || request.destination() == null
                || request.destination().isBlank()
                || request.destination().length() > 254) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid recovery channel and destination are required."
            );
        }

        if (request.challengeId() == null
                || request.verificationToken() == null
                || !request.verificationToken()
                        .matches("[A-Za-z0-9_-]{43}")) {

            throw invalidVerificationToken();
        }

        if (request.newPassword() == null
                || request.newPassword().isBlank()
                || request.newPassword().length() > 72) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid new password is required."
            );
        }

        if (request.confirmPassword() == null
                || request.confirmPassword().isBlank()
                || request.confirmPassword().length() > 72) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid password confirmation is required."
            );
        }
    }

    private static ResponseStatusException
    invalidVerificationToken() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid or expired verification token."
        );
    }

    public record PasswordResetRequest(
            CustomerOtpChannel channel,
            String destination,
            UUID challengeId,
            String verificationToken,
            String newPassword,
            String confirmPassword) {

        @Override
        public String toString() {

            return "PasswordResetRequest[REDACTED]";
        }
    }

    public record PasswordResetResult(
            boolean success,
            String message) {
    }
}