package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.CustomerAuthOtpChallenge;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.enums.CustomerOtpDeliveryStatus;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerAuthOtpChallengeRepository;
import com.sangam.sangamdairybackend.util.CustomerOtpSecurityUtil;
import com.sangam.sangamdairybackend.util.CustomerMobileNumberUtil;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerAuthOtpTransactionService {

    private static final int OTP_VALIDITY_SECONDS = 300;

    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private static final int MAX_ATTEMPTS = 5;

    private static final int MAX_CUMULATIVE_FAILED_ATTEMPTS = 5;

    private static final int FAILED_ATTEMPT_WINDOW_SECONDS = 900;

    private static final int MAX_REQUESTS_PER_15_MINUTES = 3;

    private static final int MAX_REQUESTS_PER_HOUR = 5;

    private final CustomerAuthOtpChallengeRepository repository;

    private final CustomerRepository customerRepository;

    private final CustomerAuthOtpLockService lockService;

    private final CustomerOtpSecurityUtil securityUtil;

    @PersistenceContext
    private EntityManager entityManager;

    public CustomerAuthOtpTransactionService(
            CustomerAuthOtpChallengeRepository repository,
            CustomerRepository customerRepository,
            CustomerAuthOtpLockService lockService,
            CustomerOtpSecurityUtil securityUtil) {

        this.repository = repository;
        this.customerRepository = customerRepository;
        this.lockService = lockService;
        this.securityUtil = securityUtil;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<PreparedOtp> prepareOtp(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String requestedDestination) {

        validateChannelAndPurpose(channel, purpose);

        String destination = lockService.lockDestination(
                channel,
                requestedDestination
        );

        String customerId = null;

        if (isRegistration(purpose)) {

            boolean alreadyRegistered = switch (channel) {

                case EMAIL ->
                        customerRepository.countByNormalizedEmail(
                                destination
                        ) > 0;

                case MOBILE ->
                        customerRepository.existsByPhone(
                                CustomerMobileNumberUtil.toLocalNumber(
                                        destination
                                )
                        );
            };

            if (alreadyRegistered) {
                return Optional.empty();
            }

        } else {

            Optional<Customer> candidate = switch (channel) {

                case EMAIL ->
                        customerRepository
                                .findActiveVerifiedCustomerByEmail(
                                        destination
                                );

                case MOBILE ->
                        customerRepository
                                .findActiveVerifiedCustomerByPhone(
                                        CustomerMobileNumberUtil
                                                .toLocalNumber(destination)
                                );
            };

            if (candidate.isEmpty()) {
                return Optional.empty();
            }

            Optional<Customer> lockedCustomer =
                    findFreshLockedCustomer(
                            candidate.get().getId()
                    );

            if (lockedCustomer.isEmpty()
                    || !eligible(
                            lockedCustomer.get(),
                            channel,
                            destination
                    )) {

                return Optional.empty();
            }

            customerId = lockedCustomer.get().getId();
        }

        Instant now = currentTime();

        enforceRequestLimits(
                channel,
                destination,
                customerId,
                now
        );

        repository.findCurrentChallengeForUpdate(
                channel,
                destination,
                purpose
        ).ifPresent(existing -> {

            existing.setInvalidatedAt(now);

            repository.saveAndFlush(existing);
        });

        UUID challengeId = UUID.randomUUID();

        String otp = securityUtil.generateOtp();

        CustomerAuthOtpChallenge challenge =
                new CustomerAuthOtpChallenge();

        challenge.setChallengeId(challengeId);
        challenge.setCustomerId(customerId);
        challenge.setChannel(channel);
        challenge.setPurpose(purpose);
        challenge.setDestination(destination);

        challenge.setOtpHash(
                securityUtil.hashChallengeOtp(
                        challengeId,
                        channel,
                        purpose,
                        destination,
                        customerId,
                        otp
                )
        );

        challenge.setDeliveryStatus(
                CustomerOtpDeliveryStatus.PENDING
        );

        challenge.setFailedAttempts(0);
        challenge.setMaxAttempts(MAX_ATTEMPTS);
        challenge.setCreatedAt(now);

        challenge.setExpiresAt(
                now.plusSeconds(OTP_VALIDITY_SECONDS)
        );

        challenge.setResendAvailableAt(
                now.plusSeconds(RESEND_COOLDOWN_SECONDS)
        );

        repository.saveAndFlush(challenge);

        return Optional.of(
                new PreparedOtp(
                        challengeId,
                        channel,
                        purpose,
                        destination,
                        otp,
                        challenge.getExpiresAt(),
                        challenge.getResendAvailableAt()
                )
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markDelivered(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String requestedDestination) {

        validateChannelAndPurpose(channel, purpose);

        Objects.requireNonNull(
                challengeId,
                "Challenge ID is required."
        );

        String destination = lockService.lockDestination(
                channel,
                requestedDestination
        );

        Optional<CustomerAuthOtpChallenge> result =
                findFreshLockedChallenge(
                        challengeId,
                        channel,
                        purpose,
                        destination
                );

        if (result.isEmpty()) {
            return false;
        }

        CustomerAuthOtpChallenge challenge = result.get();

        if (challenge.getDeliveryStatus()
                != CustomerOtpDeliveryStatus.PENDING
                || challenge.getInvalidatedAt() != null
                || challenge.getConsumedAt() != null
                || challenge.getVerifiedAt() != null) {

            return false;
        }

        Instant now = currentTime();

        if (now.isBefore(challenge.getCreatedAt())
                || !now.isBefore(challenge.getExpiresAt())) {

            failPendingChallenge(challenge, now);

            return false;
        }

        challenge.setDeliveryStatus(
                CustomerOtpDeliveryStatus.DELIVERED
        );

        challenge.setDeliveredAt(now);

        repository.saveAndFlush(challenge);

        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markDeliveryFailed(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String requestedDestination) {

        validateChannelAndPurpose(channel, purpose);

        Objects.requireNonNull(
                challengeId,
                "Challenge ID is required."
        );

        String destination = lockService.lockDestination(
                channel,
                requestedDestination
        );

        Optional<CustomerAuthOtpChallenge> result =
                findFreshLockedChallenge(
                        challengeId,
                        channel,
                        purpose,
                        destination
                );

        if (result.isEmpty()) {
            return false;
        }

        CustomerAuthOtpChallenge challenge = result.get();

        if (challenge.getDeliveryStatus()
                != CustomerOtpDeliveryStatus.PENDING
                || challenge.getConsumedAt() != null
                || challenge.getVerifiedAt() != null) {

            return false;
        }

        failPendingChallenge(
                challenge,
                currentTime()
        );

        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public VerificationResult verifyOtp(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String requestedDestination,
            String submittedOtp) {

        validateChannelAndPurpose(channel, purpose);

        if (challengeId == null
                || submittedOtp == null
                || !submittedOtp.matches("[0-9]{6}")) {

            return VerificationResult.rejected();
        }

        String destination = lockService.lockDestination(
                channel,
                requestedDestination
        );

        Optional<CustomerAuthOtpChallenge> candidate =
                repository.findById(challengeId);

        if (candidate.isEmpty()) {

            return VerificationResult.rejected();
        }

        CustomerAuthOtpChallenge initial =
                candidate.get();

        if (initial.getChannel() != channel
                || initial.getPurpose() != purpose
                || !Objects.equals(
                        initial.getDestination(),
                        destination
                )) {

            return VerificationResult.rejected();
        }

        String customerId = initial.getCustomerId();

        boolean accountEligible = true;

        if (!isRegistration(purpose)) {

            if (customerId == null) {

                return VerificationResult.rejected();
            }

            Optional<Customer> lockedCustomer =
                    findFreshLockedCustomer(
                            customerId
                    );

            accountEligible = lockedCustomer.isPresent()
                    && eligible(
                            lockedCustomer.get(),
                            channel,
                            destination
                    );

        } else {

            if (customerId != null) {

                return VerificationResult.rejected();
            }

            accountEligible = switch (channel) {

                case EMAIL ->
                        customerRepository.countByNormalizedEmail(
                                destination
                        ) == 0;

                case MOBILE ->
                        !customerRepository.existsByPhone(
                                CustomerMobileNumberUtil.toLocalNumber(
                                        destination
                                )
                        );
            };
        }

        Optional<CustomerAuthOtpChallenge> result =
                findFreshLockedChallenge(
                        challengeId,
                        channel,
                        purpose,
                        destination
                );

        if (result.isEmpty()) {

            return VerificationResult.rejected();
        }

        CustomerAuthOtpChallenge challenge =
                result.get();

        Instant now = currentTime();

        if (challenge.getDeliveryStatus()
                != CustomerOtpDeliveryStatus.DELIVERED

                || challenge.getDeliveredAt() == null

                || challenge.getInvalidatedAt() != null

                || challenge.getVerifiedAt() != null

                || challenge.getConsumedAt() != null

                || challenge.getVerificationTokenHash() != null

                || now.isBefore(challenge.getDeliveredAt())

                || !now.isBefore(challenge.getExpiresAt())

                || !Objects.equals(
                        customerId,
                        challenge.getCustomerId()
                )) {

            return VerificationResult.rejected();
        }

        if (!accountEligible) {

            challenge.setInvalidatedAt(now);

            repository.saveAndFlush(challenge);

            return VerificationResult.rejected();
        }

        if (challenge.getFailedAttempts()
                >= challenge.getMaxAttempts()) {

            challenge.setInvalidatedAt(now);

            repository.saveAndFlush(challenge);

            return VerificationResult.rejected();
        }

        if (failedAttemptLimitReached(
                channel,
                destination,
                customerId,
                now
        )) {

            return VerificationResult.rejected();
        }

        boolean matches =
                securityUtil.matchesChallengeOtp(
                        challengeId,
                        channel,
                        purpose,
                        destination,
                        customerId,
                        submittedOtp,
                        challenge.getOtpHash()
                );

        if (!matches) {

            int failedAttempts =
                    challenge.getFailedAttempts() + 1;

            challenge.setFailedAttempts(
                    failedAttempts
            );

            if (failedAttempts
                    >= challenge.getMaxAttempts()) {

                challenge.setInvalidatedAt(now);
            }

            repository.saveAndFlush(challenge);

            return VerificationResult.rejected();
        }

        String verificationToken =
                securityUtil.generateVerificationToken();

        Instant tokenExpiresAt =
                now.plusSeconds(600);

        challenge.setVerifiedAt(now);

        challenge.setVerificationTokenHash(
                securityUtil.hashChallengeToken(
                        challengeId,
                        channel,
                        purpose,
                        destination,
                        customerId,
                        verificationToken
                )
        );

        challenge.setVerificationTokenExpiresAt(
                tokenExpiresAt
        );

        repository.saveAndFlush(challenge);

        return new VerificationResult(
                true,
                challengeId,
                verificationToken,
                tokenExpiresAt
        );
    }

    public record VerificationResult(
            boolean verified,
            UUID challengeId,
            String verificationToken,
            Instant verificationTokenExpiresAt) {

        public static VerificationResult rejected() {

            return new VerificationResult(
                    false,
                    null,
                    null,
                    null
            );
        }

        @Override
        public String toString() {

            return "VerificationResult[REDACTED]";
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public ConsumedVerification consumeVerificationToken(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String requestedDestination,
            String verificationToken) {

        validateChannelAndPurpose(channel, purpose);

        if (challengeId == null
                || verificationToken == null
                || !verificationToken.matches("[A-Za-z0-9_-]{43}")) {

            throw invalidVerificationToken();
        }

        String destination = lockService.lockDestination(
                channel,
                requestedDestination
        );

        Optional<CustomerAuthOtpChallenge> candidate =
                repository.findById(challengeId);

        if (candidate.isEmpty()) {

            throw invalidVerificationToken();
        }

        CustomerAuthOtpChallenge initial =
                candidate.get();

        if (initial.getChannel() != channel
                || initial.getPurpose() != purpose
                || !Objects.equals(
                        initial.getDestination(),
                        destination
                )) {

            throw invalidVerificationToken();
        }

        String customerId = initial.getCustomerId();

        if (isRegistration(purpose)) {

            if (customerId != null) {

                throw invalidVerificationToken();
            }

            boolean alreadyRegistered = switch (channel) {

                case EMAIL ->
                        customerRepository.countByNormalizedEmail(
                                destination
                        ) > 0;

                case MOBILE ->
                        customerRepository.existsByPhone(
                                CustomerMobileNumberUtil.toLocalNumber(
                                        destination
                                )
                        );
            };

            if (alreadyRegistered) {

                throw invalidVerificationToken();
            }

        } else {

            if (customerId == null) {

                throw invalidVerificationToken();
            }

            Optional<Customer> lockedCustomer =
                    findFreshLockedCustomer(
                            customerId
                    );

            if (lockedCustomer.isEmpty()
                    || !eligible(
                            lockedCustomer.get(),
                            channel,
                            destination
                    )) {

                throw invalidVerificationToken();
            }
        }

        CustomerAuthOtpChallenge challenge =
                findFreshLockedChallenge(
                        challengeId,
                        channel,
                        purpose,
                        destination
                ).orElseThrow(
                        CustomerAuthOtpTransactionService
                                ::invalidVerificationToken
                );

        Instant now = currentTime();

        if (challenge.getDeliveryStatus()
                != CustomerOtpDeliveryStatus.DELIVERED

                || challenge.getDeliveredAt() == null

                || challenge.getVerifiedAt() == null

                || challenge.getInvalidatedAt() != null

                || challenge.getConsumedAt() != null

                || challenge.getVerificationTokenHash() == null

                || challenge.getVerificationTokenExpiresAt() == null

                || challenge.getFailedAttempts()
                        >= challenge.getMaxAttempts()

                || now.isBefore(challenge.getVerifiedAt())

                || !now.isBefore(
                        challenge.getVerificationTokenExpiresAt()
                )

                || !Objects.equals(
                        customerId,
                        challenge.getCustomerId()
                )) {

            throw invalidVerificationToken();
        }

        boolean matches =
                securityUtil.matchesChallengeToken(
                        challengeId,
                        channel,
                        purpose,
                        destination,
                        customerId,
                        verificationToken,
                        challenge.getVerificationTokenHash()
                );

        if (!matches) {

            throw invalidVerificationToken();
        }

        challenge.setConsumedAt(now);

        repository.saveAndFlush(challenge);

        return new ConsumedVerification(
                challengeId,
                customerId,
                channel,
                purpose,
                destination,
                now
        );
    }

    private static ResponseStatusException
    invalidVerificationToken() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid or expired verification token."
        );
    }

    public record ConsumedVerification(
            UUID challengeId,
            String customerId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            Instant consumedAt) {

        @Override
        public String toString() {

            return "ConsumedVerification[REDACTED]";
        }
    }


    private Optional<Customer> findFreshLockedCustomer(
            String customerId) {

        Optional<Customer> result =
                customerRepository.findCustomerByIdForUpdate(
                        customerId
                );

        result.ifPresent(customer ->
                entityManager.refresh(
                        customer,
                        LockModeType.PESSIMISTIC_WRITE
                )
        );

        return result;
    }

    private Optional<CustomerAuthOtpChallenge>
    findFreshLockedChallenge(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination) {

        Optional<CustomerAuthOtpChallenge> result =
                repository.findChallengeForUpdate(
                        challengeId,
                        channel,
                        purpose,
                        destination
                );

        result.ifPresent(challenge ->
                entityManager.refresh(
                        challenge,
                        LockModeType.PESSIMISTIC_WRITE
                )
        );

        return result;
    }


    private void failPendingChallenge(
            CustomerAuthOtpChallenge challenge,
            Instant now) {

        challenge.setDeliveryStatus(
                CustomerOtpDeliveryStatus.FAILED
        );

        challenge.setDeliveredAt(null);

        if (challenge.getInvalidatedAt() == null) {

            challenge.setInvalidatedAt(
                    now.isBefore(challenge.getCreatedAt())
                            ? challenge.getCreatedAt()
                            : now
            );
        }

        repository.saveAndFlush(challenge);
    }

    private void enforceRequestLimits(
            CustomerOtpChannel channel,
            String destination,
            String customerId,
            Instant now) {

        if (failedAttemptLimitReached(
                channel,
                destination,
                customerId,
                now
        )) {

            throw rateLimit();
        }

        var previous = repository
                .findFirstByChannelAndDestinationOrderByCreatedAtDescChallengeIdDesc(
                        channel,
                        destination
                );

        if (previous.isPresent()
                && now.isBefore(
                        previous.get().getResendAvailableAt()
                )) {

            throw rateLimit();
        }

        Instant fifteenMinutesAgo =
                now.minusSeconds(900);

        Instant oneHourAgo =
                now.minusSeconds(3600);

        if (repository
                .countByChannelAndDestinationAndCreatedAtAfter(
                        channel,
                        destination,
                        fifteenMinutesAgo
                ) >= MAX_REQUESTS_PER_15_MINUTES

                || repository
                .countByChannelAndDestinationAndCreatedAtAfter(
                        channel,
                        destination,
                        oneHourAgo
                ) >= MAX_REQUESTS_PER_HOUR) {

            throw rateLimit();
        }

        if (customerId != null
                && (
                        repository.countByCustomerIdAndCreatedAtAfter(
                                customerId,
                                now.minusSeconds(
                                        RESEND_COOLDOWN_SECONDS
                                )
                        ) > 0

                        || repository.countByCustomerIdAndCreatedAtAfter(
                                customerId,
                                fifteenMinutesAgo
                        ) >= MAX_REQUESTS_PER_15_MINUTES

                        || repository.countByCustomerIdAndCreatedAtAfter(
                                customerId,
                                oneHourAgo
                        ) >= MAX_REQUESTS_PER_HOUR
                )) {

            throw rateLimit();
        }
    }

    private boolean failedAttemptLimitReached(
            CustomerOtpChannel channel,
            String destination,
            String customerId,
            Instant now) {

        // Include the maximum OTP lifetime because existing
        // counters are associated with challenge creation time.

        Instant since = now.minusSeconds(
                FAILED_ATTEMPT_WINDOW_SECONDS
                        + OTP_VALIDITY_SECONDS
        );

        long destinationFailures =
                repository.sumFailedAttemptsByDestinationSince(
                        channel,
                        destination,
                        since
                );

        if (destinationFailures
                >= MAX_CUMULATIVE_FAILED_ATTEMPTS) {

            return true;
        }

        if (customerId == null) {

            return false;
        }

        long accountFailures =
                repository.sumFailedAttemptsByCustomerSince(
                        customerId,
                        since
                );

        return accountFailures
                >= MAX_CUMULATIVE_FAILED_ATTEMPTS;
    }

    private boolean eligible(
            Customer customer,
            CustomerOtpChannel channel,
            String destination) {

        if (!Boolean.TRUE.equals(customer.getActive())) {
            return false;
        }

        return switch (channel) {

            case EMAIL ->
                    customer.isEmailVerified()
                    && customer.getEmailVerifiedAt() != null
                    && customer.getEmail() != null
                    && destination.equals(
                            customer.getEmail()
                                    .trim()
                                    .toLowerCase(Locale.ROOT)
                    );

            case MOBILE ->
                    customer.isMobileVerified()
                    && customer.getMobileVerifiedAt() != null
                    && Objects.equals(
                            customer.getPhone(),
                            CustomerMobileNumberUtil.toLocalNumber(
                                    destination
                            )
                    );
        };
    }

    private static boolean isRegistration(
            CustomerOtpPurpose purpose) {

        return purpose == CustomerOtpPurpose.EMAIL_REGISTRATION
                || purpose == CustomerOtpPurpose.MOBILE_REGISTRATION;
    }

    private static void validateChannelAndPurpose(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose) {

        if (channel == null || purpose == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "OTP channel and purpose are required."
            );
        }

        boolean valid = switch (purpose) {

            case EMAIL_REGISTRATION, EMAIL_LOGIN ->
                    channel == CustomerOtpChannel.EMAIL;

            case MOBILE_REGISTRATION, MOBILE_LOGIN ->
                    channel == CustomerOtpChannel.MOBILE;

            case PASSWORD_RESET -> true;
        };

        if (!valid) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid OTP channel and purpose."
            );
        }
    }

    private static Instant currentTime() {

        return Instant.now()
                .truncatedTo(ChronoUnit.MICROS);
    }

    private static ResponseStatusException rateLimit() {

        return new ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS,
                "Too many OTP requests. Please try again later."
        );
    }

    public record PreparedOtp(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String otp,
            Instant expiresAt,
            Instant resendAvailableAt) {

        @Override
        public String toString() {
            return "PreparedOtp[REDACTED]";
        }
    }
}