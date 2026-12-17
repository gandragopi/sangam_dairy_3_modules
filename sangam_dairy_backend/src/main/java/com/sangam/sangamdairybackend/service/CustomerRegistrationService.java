package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.util.CustomerMobileNumberUtil;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class CustomerRegistrationService {

    private final CustomerRepository customerRepository;

    private final CustomerPasswordSecurityService passwordSecurityService;

    private final CustomerAuthOtpTransactionService otpTransactionService;

    private final CustomerAuthOtpLockService otpLockService;

    public CustomerRegistrationService(
            CustomerRepository customerRepository,
            CustomerPasswordSecurityService passwordSecurityService,
            CustomerAuthOtpTransactionService otpTransactionService,
            CustomerAuthOtpLockService otpLockService) {

        this.customerRepository = customerRepository;
        this.passwordSecurityService = passwordSecurityService;
        this.otpTransactionService = otpTransactionService;
        this.otpLockService = otpLockService;
    }

    @Transactional
    public RegistrationResult register(
            RegistrationRequest request) {

        if (request == null) {

            throw badRequest(
                    "Registration details are required."
            );
        }

        if (request.registrationChannel() == null) {

            throw badRequest(
                    "Registration channel is required."
            );
        }

        String name = normalizeName(request.name());

        String mobile =
                CustomerMobileNumberUtil.normalize(
                        request.mobileNumber()
                );

        String localPhone =
                CustomerMobileNumberUtil.toLocalNumber(
                        mobile
                );

        String email = normalizeOptionalEmail(
                request.email()
        );

        if (request.registrationChannel()
                == CustomerOtpChannel.EMAIL
                && email == null) {

            throw badRequest(
                    "Email is required for email registration."
            );
        }

        requireVerificationProof(
                request.mobileChallengeId(),
                request.mobileVerificationToken()
        );

        if (email != null) {

            requireVerificationProof(
                    request.emailChallengeId(),
                    request.emailVerificationToken()
            );

        } else if (request.emailChallengeId() != null
                || request.emailVerificationToken() != null) {

            throw badRequest(
                    "Email verification details require an email address."
            );
        }

        String encodedPassword =
                passwordSecurityService.encodeNewPassword(
                        request.password()
                );

        // Always acquire destination locks in the same order.
        // EMAIL first, followed by MOBILE.

        if (email != null) {

            otpLockService.lockDestination(
                    CustomerOtpChannel.EMAIL,
                    email
            );
        }

        otpLockService.lockDestination(
                CustomerOtpChannel.MOBILE,
                mobile
        );

        CustomerAuthOtpTransactionService.ConsumedVerification
                emailVerification = null;

        if (email != null) {

            emailVerification =
                    otpTransactionService.consumeVerificationToken(
                            request.emailChallengeId(),
                            CustomerOtpChannel.EMAIL,
                            CustomerOtpPurpose.EMAIL_REGISTRATION,
                            email,
                            request.emailVerificationToken()
                    );
        }

        CustomerAuthOtpTransactionService.ConsumedVerification
                mobileVerification =
                otpTransactionService.consumeVerificationToken(
                        request.mobileChallengeId(),
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_REGISTRATION,
                        mobile,
                        request.mobileVerificationToken()
                );

        if (customerRepository.existsByPhone(localPhone)) {

            throw registrationConflict();
        }

        if (email != null
                && customerRepository.countByNormalizedEmail(
                        email
                ) > 0) {

            throw registrationConflict();
        }

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        Customer customer = new Customer();

        customer.setName(name);
        customer.setPhone(localPhone);
        customer.setEmail(email);
        customer.setPassword(encodedPassword);

        customer.setActive(true);
        customer.setTotalOrders(0);
        customer.setTotalSpent(0.0);
        customer.setTokenVersion(0L);
        customer.setPasswordChangedAt(now);

        customer.setMobileVerified(true);

        customer.setMobileVerifiedAt(
                mobileVerification.consumedAt()
        );

        if (emailVerification != null) {

            customer.setEmailVerified(true);

            customer.setEmailVerifiedAt(
                    emailVerification.consumedAt()
            );

        } else {

            customer.setEmailVerified(false);
            customer.setEmailVerifiedAt(null);
        }

        Customer saved;

        try {

            saved = customerRepository.saveAndFlush(
                    customer
            );

        } catch (DataIntegrityViolationException exception) {

            throw registrationConflict();
        }

        return new RegistrationResult(
                true,
                saved.getId(),
                saved.isMobileVerified(),
                saved.isEmailVerified(),
                "Registration successful."
        );
    }

    private static String normalizeName(String value) {

        if (value == null || value.isBlank()) {

            throw badRequest(
                    "Customer name is required."
            );
        }

        String normalized = value.strip();

        if (normalized.codePointCount(
                0, normalized.length()) > 255
                || normalized.codePoints()
                        .anyMatch(Character::isISOControl)) {

            throw badRequest(
                    "Invalid customer name."
            );
        }

        return normalized;
    }

    private static String normalizeOptionalEmail(
            String value) {

        if (value == null || value.isBlank()) {

            return null;
        }

        return CustomerAuthOtpLockService
                .normalizeDestination(
                        CustomerOtpChannel.EMAIL,
                        value
                );
    }

    private static void requireVerificationProof(
            UUID challengeId,
            String verificationToken) {

        if (challengeId == null
                || verificationToken == null
                || !verificationToken.matches(
                        "[A-Za-z0-9_-]{43}"
                )) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Valid contact verification is required."
            );
        }
    }

    private static ResponseStatusException badRequest(
            String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    private static ResponseStatusException
    registrationConflict() {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Registration could not be completed."
        );
    }

    public record RegistrationRequest(
            CustomerOtpChannel registrationChannel,
            String name,
            String email,
            String mobileNumber,
            String password,
            UUID emailChallengeId,
            String emailVerificationToken,
            UUID mobileChallengeId,
            String mobileVerificationToken) {

        @Override
        public String toString() {

            return "RegistrationRequest[REDACTED]";
        }
    }

    public record RegistrationResult(
            boolean success,
            String customerId,
            boolean mobileVerified,
            boolean emailVerified,
            String message) {

        @Override
        public String toString() {

            return "RegistrationResult[REDACTED]";
        }
    }
}