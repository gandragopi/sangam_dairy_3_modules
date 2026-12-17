package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.InOrder;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerAuthOtpServiceTest {

    private static final String EMAIL =
            "customer@example.test";

    private static final String MOBILE =
            "+919000000093";

    private static final String OTP = "123456";

    private CustomerAuthOtpTransactionService
            transactionService;

    private CustomerAuthOtpDeliveryService
            deliveryService;

    private CustomerAuthOtpService service;

    @BeforeEach
    void setUp() {

        transactionService =
                mock(CustomerAuthOtpTransactionService.class);

        deliveryService =
                mock(CustomerAuthOtpDeliveryService.class);

        service = new CustomerAuthOtpService(
                transactionService,
                deliveryService
        );
    }

    private CustomerAuthOtpTransactionService.PreparedOtp
    prepared(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination) {

        Instant now = Instant.now();

        return new CustomerAuthOtpTransactionService.PreparedOtp(
                UUID.randomUUID(),
                channel,
                purpose,
                destination,
                OTP,
                now.plusSeconds(300),
                now.plusSeconds(60)
        );
    }

    private CustomerAuthOtpTransactionService.PreparedOtp
    prepareEmailLogin() {

        var prepared = prepared(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL
        );

        when(transactionService.prepareOtp(
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        )).thenReturn(Optional.of(prepared));

        return prepared;
    }

    private void allowDeliveryConfirmation(
            CustomerAuthOtpTransactionService.PreparedOtp prepared) {

        when(transactionService.markDelivered(
                prepared.challengeId(),
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        )).thenReturn(true);
    }

    private CustomerAuthOtpService.OtpRequestResult
    requestEmailLogin() {

        return service.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL
        );
    }

    private void assertAccepted(
            CustomerAuthOtpService.OtpRequestResult result) {

        assertTrue(result.accepted());

        assertNotNull(result.challengeId());

        assertEquals(
                "If the request is eligible, a verification code will be sent.",
                result.message()
        );

        assertEquals(300, result.expiresInSeconds());

        assertEquals(60, result.resendAfterSeconds());
    }

    private void assertStatus(
            HttpStatus expected,
            Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                expected,
                exception.getStatusCode()
        );
    }

    @Test
    void eligibleEmailRequestReturnsRealChallengeId() {

        var prepared = prepareEmailLogin();

        allowDeliveryConfirmation(prepared);

        var result = requestEmailLogin();

        assertAccepted(result);

        assertEquals(
                prepared.challengeId(),
                result.challengeId()
        );
    }

    @Test
    void emailDeliveryUsesCorrectOperationOrder() {

        var prepared = prepareEmailLogin();

        allowDeliveryConfirmation(prepared);

        requestEmailLogin();

        InOrder order = inOrder(
                deliveryService,
                transactionService
        );

        order.verify(deliveryService)
                .requireAvailable(CustomerOtpChannel.EMAIL);

        order.verify(transactionService)
                .prepareOtp(
                        prepared.channel(),
                        prepared.purpose(),
                        prepared.destination()
                );

        order.verify(deliveryService)
                .deliverOtp(
                        prepared.channel(),
                        prepared.purpose(),
                        prepared.destination(),
                        prepared.otp()
                );

        order.verify(transactionService)
                .markDelivered(
                        prepared.challengeId(),
                        prepared.channel(),
                        prepared.purpose(),
                        prepared.destination()
                );

        order.verifyNoMoreInteractions();
    }

    @Test
    void emailDestinationIsNormalized() {

        var prepared = prepareEmailLogin();

        allowDeliveryConfirmation(prepared);

        var result = service.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                "  CUSTOMER@EXAMPLE.TEST  "
        );

        assertEquals(
                prepared.challengeId(),
                result.challengeId()
        );

        verify(transactionService).prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL
        );
    }

    @Test
    void mobileDestinationIsNormalized() {

        var prepared = prepared(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                MOBILE
        );

        when(transactionService.prepareOtp(
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        )).thenReturn(Optional.of(prepared));

        allowDeliveryConfirmation(prepared);

        var result = service.requestOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                "9000000093"
        );

        assertAccepted(result);

        assertEquals(
                prepared.challengeId(),
                result.challengeId()
        );

        verify(deliveryService).deliverOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                MOBILE,
                OTP
        );
    }

    @Test
    void unknownAccountReceivesGenericResponse() {

        when(transactionService.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL
        )).thenReturn(Optional.empty());

        assertAccepted(requestEmailLogin());

        verify(deliveryService)
                .requireAvailable(CustomerOtpChannel.EMAIL);

        verifyNoMoreInteractions(deliveryService);

        verify(transactionService).prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL
        );

        verifyNoMoreInteractions(transactionService);
    }

    @Test
    void duplicateRegistrationReceivesGenericResponse() {

        when(transactionService.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                EMAIL
        )).thenReturn(Optional.empty());

        assertAccepted(service.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                EMAIL
        ));

        verify(deliveryService)
                .requireAvailable(CustomerOtpChannel.EMAIL);

        verifyNoMoreInteractions(deliveryService);
    }

    @Test
    void unknownPasswordResetReceivesGenericResponse() {

        when(transactionService.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                EMAIL
        )).thenReturn(Optional.empty());

        assertAccepted(service.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                EMAIL
        ));

        verify(deliveryService)
                .requireAvailable(CustomerOtpChannel.EMAIL);

        verifyNoMoreInteractions(deliveryService);
    }

    @Test
    void rateLimitedRequestReceivesGenericResponse() {

        when(transactionService.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL
        )).thenThrow(new ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS
        ));

        assertAccepted(requestEmailLogin());

        verify(deliveryService)
                .requireAvailable(CustomerOtpChannel.EMAIL);

        verifyNoMoreInteractions(deliveryService);
    }

    @Test
    void unavailableProviderPreventsChallengeCreation() {

        doThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE
        )).when(deliveryService)
                .requireAvailable(CustomerOtpChannel.EMAIL);

        assertStatus(
                HttpStatus.SERVICE_UNAVAILABLE,
                this::requestEmailLogin
        );

        verifyNoInteractions(transactionService);
    }

    @Test
    void unavailableSmsProviderPreventsChallengeCreation() {

        doThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE
        )).when(deliveryService)
                .requireAvailable(CustomerOtpChannel.MOBILE);

        assertStatus(
                HttpStatus.SERVICE_UNAVAILABLE,
                () -> service.requestOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        MOBILE
                )
        );

        verifyNoInteractions(transactionService);
    }

    @Test
    void deliveryFailureInvalidatesPendingChallenge() {

        var prepared = prepareEmailLogin();

        doThrow(new IllegalStateException(
                "Simulated delivery failure"
        )).when(deliveryService).deliverOtp(
                prepared.channel(),
                prepared.purpose(),
                prepared.destination(),
                prepared.otp()
        );

        var result = requestEmailLogin();

        assertAccepted(result);

        assertNotEquals(
                prepared.challengeId(),
                result.challengeId()
        );

        verify(transactionService).markDeliveryFailed(
                prepared.challengeId(),
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        );

        verify(transactionService, never()).markDelivered(
                any(), any(), any(), any()
        );
    }

    @Test
    void rejectedDeliveryConfirmationInvalidatesChallenge() {

        var prepared = prepareEmailLogin();

        var result = requestEmailLogin();

        assertAccepted(result);

        assertNotEquals(
                prepared.challengeId(),
                result.challengeId()
        );

        verify(transactionService).markDeliveryFailed(
                prepared.challengeId(),
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        );
    }

    @Test
    void deliveryConfirmationExceptionReturnsUnavailable() {

        var prepared = prepareEmailLogin();

        when(transactionService.markDelivered(
                prepared.challengeId(),
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        )).thenThrow(new IllegalStateException(
                "Simulated persistence failure"
        ));

        assertStatus(
                HttpStatus.SERVICE_UNAVAILABLE,
                this::requestEmailLogin
        );

        verify(transactionService).markDeliveryFailed(
                prepared.challengeId(),
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        );
    }

    @Test
    void failureStatePersistenceExceptionReturnsUnavailable() {

        var prepared = prepareEmailLogin();

        doThrow(new IllegalStateException(
                "Simulated delivery failure"
        )).when(deliveryService).deliverOtp(
                prepared.channel(),
                prepared.purpose(),
                prepared.destination(),
                prepared.otp()
        );

        doThrow(new IllegalStateException(
                "Simulated database failure"
        )).when(transactionService).markDeliveryFailed(
                prepared.challengeId(),
                prepared.channel(),
                prepared.purpose(),
                prepared.destination()
        );

        assertStatus(
                HttpStatus.SERVICE_UNAVAILABLE,
                this::requestEmailLogin
        );
    }

    @Test
    void nullChannelIsRejected() {

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.requestOtp(
                        null,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        EMAIL
                )
        );

        verifyNoInteractions(
                deliveryService,
                transactionService
        );
    }

    @Test
    void nullPurposeIsRejected() {

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.requestOtp(
                        CustomerOtpChannel.EMAIL,
                        null,
                        EMAIL
                )
        );

        verifyNoInteractions(
                deliveryService,
                transactionService
        );
    }

    @Test
    void incompatibleChannelAndPurposeAreRejected() {

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.requestOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        EMAIL
                )
        );

        verifyNoInteractions(
                deliveryService,
                transactionService
        );
    }

    @Test
    void invalidMobileNumberIsRejectedBeforeDelivery() {

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.requestOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        "123"
                )
        );

        verifyNoInteractions(
                deliveryService,
                transactionService
        );
    }

    @Test
    void validOtpReturnsVerificationToken() {

        UUID challengeId = UUID.randomUUID();

        var verified =
                new CustomerAuthOtpTransactionService
                        .VerificationResult(
                                true,
                                challengeId,
                                "A".repeat(43),
                                Instant.now().plusSeconds(600)
                        );

        when(transactionService.verifyOtp(
                challengeId,
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL,
                OTP
        )).thenReturn(verified);

        var result = service.verifyOtp(
                challengeId,
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL,
                OTP
        );

        assertSame(verified, result);

        verifyNoInteractions(deliveryService);
    }

    @Test
    void rejectedOtpReturnsUnauthorized() {

        UUID challengeId = UUID.randomUUID();

        when(transactionService.verifyOtp(
                challengeId,
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL,
                OTP
        )).thenReturn(
                new CustomerAuthOtpTransactionService
                        .VerificationResult(
                                false,
                                null,
                                null,
                                null
                        )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.verifyOtp(
                        challengeId,
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        EMAIL,
                        OTP
                )
        );
    }

    @Test
    void malformedOtpIsRejectedBeforeTransaction() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.verifyOtp(
                        UUID.randomUUID(),
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        EMAIL,
                        "12345"
                )
        );

        verifyNoInteractions(
                deliveryService,
                transactionService
        );
    }

    @Test
    void nullChallengeIdIsRejectedBeforeTransaction() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.verifyOtp(
                        null,
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        EMAIL,
                        OTP
                )
        );

        verifyNoInteractions(
                deliveryService,
                transactionService
        );
    }

    @Test
    void verificationNormalizesDestination() {

        UUID challengeId = UUID.randomUUID();

        var verified =
                new CustomerAuthOtpTransactionService
                        .VerificationResult(
                                true,
                                challengeId,
                                "A".repeat(43),
                                Instant.now().plusSeconds(600)
                        );

        when(transactionService.verifyOtp(
                challengeId,
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                EMAIL,
                OTP
        )).thenReturn(verified);

        assertSame(
                verified,
                service.verifyOtp(
                        challengeId,
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        " CUSTOMER@EXAMPLE.TEST ",
                        OTP
                )
        );
    }

    @Test
    void requestResultDoesNotExposeSensitiveDataInToString() {

        var prepared = prepareEmailLogin();

        allowDeliveryConfirmation(prepared);

        var result = requestEmailLogin();

        assertEquals(
                "OtpRequestResult[REDACTED]",
                result.toString()
        );

        assertFalse(result.toString().contains(OTP));

        assertFalse(result.toString().contains(EMAIL));

        assertFalse(result.toString().contains(
                prepared.challengeId().toString()
        ));
    }
}