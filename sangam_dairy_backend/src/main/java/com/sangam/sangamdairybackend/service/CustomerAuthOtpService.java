package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerAuthOtpService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    CustomerAuthOtpService.class
            );

    private static final int OTP_VALIDITY_SECONDS = 300;

    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private static final String REQUEST_MESSAGE =
            "If the request is eligible, a verification code will be sent.";

    private final CustomerAuthOtpTransactionService
            transactionService;

    private final CustomerAuthOtpDeliveryService
            deliveryService;

    public CustomerAuthOtpService(
            CustomerAuthOtpTransactionService transactionService,
            CustomerAuthOtpDeliveryService deliveryService) {

        this.transactionService = transactionService;
        this.deliveryService = deliveryService;
    }

    @Transactional(propagation = Propagation.NEVER)
    public OtpRequestResult requestOtp(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String requestedDestination) {

        validateChannelAndPurpose(channel, purpose);

        String destination =
                CustomerAuthOtpLockService.normalizeDestination(
                        channel,
                        requestedDestination
                );

        deliveryService.requireAvailable(channel);

        Optional<CustomerAuthOtpTransactionService.PreparedOtp>
                preparedResult;

        try {

            preparedResult =
                    transactionService.prepareOtp(
                            channel,
                            purpose,
                            destination
                    );

        } catch (ResponseStatusException exception) {

            if (exception.getStatusCode().value()
                    == HttpStatus.TOO_MANY_REQUESTS.value()) {

                return acceptedResponse(UUID.randomUUID());
            }

            throw exception;
        }

        if (preparedResult.isEmpty()) {

            return acceptedResponse(UUID.randomUUID());
        }

        CustomerAuthOtpTransactionService.PreparedOtp prepared =
                preparedResult.get();

        try {

            deliveryService.deliverOtp(
                    prepared.channel(),
                    prepared.purpose(),
                    prepared.destination(),
                    prepared.otp()
            );

        } catch (RuntimeException exception) {

            log.warn(
                    "Customer authentication OTP delivery failed."
            );

            invalidatePendingChallenge(prepared);

            return acceptedResponse(UUID.randomUUID());
        }

        boolean delivered;

        try {

            delivered =
                    transactionService.markDelivered(
                            prepared.challengeId(),
                            prepared.channel(),
                            prepared.purpose(),
                            prepared.destination()
                    );

        } catch (RuntimeException exception) {

            log.error(
                    "Customer authentication OTP delivery state could not be confirmed."
            );

            invalidatePendingChallenge(prepared);

            throw temporarilyUnavailable();
        }

        if (!delivered) {

            invalidatePendingChallenge(prepared);

            return acceptedResponse(UUID.randomUUID());
        }

        return acceptedResponse(prepared.challengeId());
    }

    @Transactional(propagation = Propagation.NEVER)
    public CustomerAuthOtpTransactionService.VerificationResult
    verifyOtp(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String requestedDestination,
            String submittedOtp) {

        validateChannelAndPurpose(channel, purpose);

        String destination =
                CustomerAuthOtpLockService.normalizeDestination(
                        channel,
                        requestedDestination
                );

        if (challengeId == null
                || submittedOtp == null
                || !submittedOtp.matches("[0-9]{6}")) {

            throw invalidOtp();
        }

        CustomerAuthOtpTransactionService.VerificationResult
                result =
                transactionService.verifyOtp(
                        challengeId,
                        channel,
                        purpose,
                        destination,
                        submittedOtp
                );

        if (!result.verified()) {

            throw invalidOtp();
        }

        return result;
    }

    private void invalidatePendingChallenge(
            CustomerAuthOtpTransactionService.PreparedOtp prepared) {

        try {

            transactionService.markDeliveryFailed(
                    prepared.challengeId(),
                    prepared.channel(),
                    prepared.purpose(),
                    prepared.destination()
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Customer authentication OTP failure state could not be persisted."
            );

            throw temporarilyUnavailable();
        }
    }

    private static OtpRequestResult acceptedResponse(
            UUID challengeId) {

        return new OtpRequestResult(
                true,
                challengeId,
                REQUEST_MESSAGE,
                OTP_VALIDITY_SECONDS,
                RESEND_COOLDOWN_SECONDS
        );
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

    private static ResponseStatusException invalidOtp() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid or expired verification code."
        );
    }

    private static ResponseStatusException
    temporarilyUnavailable() {

        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "OTP service is temporarily unavailable."
        );
    }

    public record OtpRequestResult(
            boolean accepted,
            UUID challengeId,
            String message,
            int expiresInSeconds,
            int resendAfterSeconds) {

        @Override
        public String toString() {

            return "OtpRequestResult[REDACTED]";
        }
    }
}