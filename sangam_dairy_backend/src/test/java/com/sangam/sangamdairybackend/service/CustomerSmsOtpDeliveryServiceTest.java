package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerSmsOtpDeliveryServiceTest {

    private ObjectProvider<CustomerSmsOtpProvider>
            provider;

    private CustomerSmsOtpProvider smsProvider;

    private CustomerSmsOtpDeliveryService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {

        provider = mock(ObjectProvider.class);

        smsProvider = mock(CustomerSmsOtpProvider.class);

        service = new CustomerSmsOtpDeliveryService(
                provider,
                true
        );
    }

    private void assertUnavailable(Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );

        assertEquals(
                "SMS delivery is currently unavailable.",
                exception.getReason()
        );

        assertNull(exception.getCause());
    }

    @Test
    void disabledSmsRejectsAvailabilityCheck() {

        CustomerSmsOtpDeliveryService disabledService =
                new CustomerSmsOtpDeliveryService(
                        provider,
                        false
                );

        assertUnavailable(
                disabledService::requireAvailable
        );

        verifyNoInteractions(provider, smsProvider);
    }

    @Test
    void disabledSmsRejectsDelivery() {

        CustomerSmsOtpDeliveryService disabledService =
                new CustomerSmsOtpDeliveryService(
                        provider,
                        false
                );

        assertUnavailable(
                () -> disabledService.sendOtp(
                        "9000000081",
                        "123456",
                        CustomerOtpPurpose.MOBILE_LOGIN
                )
        );

        verifyNoInteractions(provider, smsProvider);
    }

    @Test
    void missingUniqueProviderRejectsAvailabilityCheck() {

        when(provider.getIfUnique()).thenReturn(null);

        assertUnavailable(service::requireAvailable);

        verifyNoInteractions(smsProvider);
    }

    @Test
    void missingUniqueProviderRejectsDelivery() {

        when(provider.getIfUnique()).thenReturn(null);

        assertUnavailable(
                () -> service.sendOtp(
                        "9000000081",
                        "123456",
                        CustomerOtpPurpose.MOBILE_LOGIN
                )
        );

        verifyNoInteractions(smsProvider);
    }

    @Test
    void providerInitializationFailureIsSanitized() {

        when(provider.getIfUnique()).thenThrow(
                new IllegalStateException(
                        "synthetic-provider-secret"
                )
        );

        assertUnavailable(service::requireAvailable);

        verifyNoInteractions(smsProvider);
    }

    @Test
    void configuredProviderPassesAvailabilityCheck() {

        when(provider.getIfUnique())
                .thenReturn(smsProvider);

        assertDoesNotThrow(service::requireAvailable);

        verifyNoInteractions(smsProvider);
    }

    @ParameterizedTest
    @EnumSource(
            value = CustomerOtpPurpose.class,
            names = {
                    "MOBILE_REGISTRATION",
                    "MOBILE_LOGIN",
                    "PASSWORD_RESET"
            }
    )
    void supportedPurposeCanBeDelivered(
            CustomerOtpPurpose purpose) {

        when(provider.getIfUnique())
                .thenReturn(smsProvider);

        service.sendOtp(
                "9000000081",
                "123456",
                purpose
        );

        verify(smsProvider).sendOtp(
                "+919000000081",
                "123456",
                purpose
        );

        verifyNoMoreInteractions(smsProvider);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "9000000081",
            "919000000081",
            "+919000000081",
            " 9000000081 "
    })
    void mobileNumberIsNormalizedBeforeDelivery(
            String mobileNumber) {

        when(provider.getIfUnique())
                .thenReturn(smsProvider);

        service.sendOtp(
                mobileNumber,
                "123456",
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        verify(smsProvider).sendOtp(
                "+919000000081",
                "123456",
                CustomerOtpPurpose.MOBILE_LOGIN
        );
    }

    @Test
    void otpWithLeadingZeroIsPreserved() {

        when(provider.getIfUnique())
                .thenReturn(smsProvider);

        service.sendOtp(
                "9000000081",
                "012345",
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        verify(smsProvider).sendOtp(
                "+919000000081",
                "012345",
                CustomerOtpPurpose.MOBILE_LOGIN
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "12345",
            "1234567",
            "abcdef",
            "12345a",
            "123 45",
            " 123456",
            "123456 "
    })
    void invalidOtpIsRejected(String otp) {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendOtp(
                        "9000000081",
                        otp,
                        CustomerOtpPurpose.MOBILE_LOGIN
                )
        );

        verifyNoInteractions(provider, smsProvider);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "1234567890",
            "900000008",
            "90000000811",
            "+449000000081",
            "90000abc81"
    })
    void invalidMobileNumberIsRejected(
            String mobileNumber) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.sendOtp(
                                mobileNumber,
                                "123456",
                                CustomerOtpPurpose.MOBILE_LOGIN
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        verifyNoInteractions(provider, smsProvider);
    }

    @ParameterizedTest
    @EnumSource(
            value = CustomerOtpPurpose.class,
            names = {
                    "EMAIL_REGISTRATION",
                    "EMAIL_LOGIN"
            }
    )
    void emailPurposeCannotUseSmsDelivery(
            CustomerOtpPurpose purpose) {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendOtp(
                        "9000000081",
                        "123456",
                        purpose
                )
        );

        verifyNoInteractions(provider, smsProvider);
    }

    @Test
    void nullPurposeIsRejected() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sendOtp(
                        "9000000081",
                        "123456",
                        null
                )
        );

        verifyNoInteractions(provider, smsProvider);
    }

    @Test
    void providerDeliveryFailureIsSanitized() {

        when(provider.getIfUnique())
                .thenReturn(smsProvider);

        doThrow(
                new IllegalStateException(
                        "synthetic-sensitive-provider-response"
                )
        ).when(smsProvider).sendOtp(
                "+919000000081",
                "123456",
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        assertUnavailable(
                () -> service.sendOtp(
                        "9000000081",
                        "123456",
                        CustomerOtpPurpose.MOBILE_LOGIN
                )
        );

        verify(smsProvider, times(1)).sendOtp(
                "+919000000081",
                "123456",
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        verifyNoMoreInteractions(smsProvider);
    }
}