package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.ArgumentCaptor;

import org.springframework.http.HttpStatus;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerAuthOtpDeliveryServiceTest {

    private JavaMailSender mailSender;

    private CustomerSmsOtpDeliveryService smsDeliveryService;

    private CustomerAuthOtpDeliveryService service;

    @BeforeEach
    void setUp() {

        mailSender = mock(JavaMailSender.class);

        smsDeliveryService =
                mock(CustomerSmsOtpDeliveryService.class);

        service = new CustomerAuthOtpDeliveryService(
                mailSender,
                smsDeliveryService,
                true,
                "no-reply@example.test"
        );
    }

    private void assertEmailUnavailable(
            Runnable operation) {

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
                "Email delivery is currently unavailable.",
                exception.getReason()
        );

        assertNull(exception.getCause());
    }

    @Test
    void enabledEmailPassesAvailabilityCheck() {

        assertDoesNotThrow(
                () -> service.requireAvailable(
                        CustomerOtpChannel.EMAIL
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @Test
    void disabledEmailRejectsAvailabilityCheck() {

        CustomerAuthOtpDeliveryService disabledService =
                new CustomerAuthOtpDeliveryService(
                        mailSender,
                        smsDeliveryService,
                        false,
                        "no-reply@example.test"
                );

        assertEmailUnavailable(
                () -> disabledService.requireAvailable(
                        CustomerOtpChannel.EMAIL
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @Test
    void disabledEmailRejectsDelivery() {

        CustomerAuthOtpDeliveryService disabledService =
                new CustomerAuthOtpDeliveryService(
                        mailSender,
                        smsDeliveryService,
                        false,
                        "no-reply@example.test"
                );

        assertEmailUnavailable(
                () -> disabledService.deliverOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        "customer@example.test",
                        "123456"
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void missingEmailSenderRejectsDelivery(
            String sender) {

        CustomerAuthOtpDeliveryService invalidService =
                new CustomerAuthOtpDeliveryService(
                        mailSender,
                        smsDeliveryService,
                        true,
                        sender
                );

        assertEmailUnavailable(
                () -> invalidService.deliverOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        "customer@example.test",
                        "123456"
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @Test
    void mobileAvailabilityDelegatesToSmsService() {

        service.requireAvailable(
                CustomerOtpChannel.MOBILE
        );

        verify(smsDeliveryService)
                .requireAvailable();

        verifyNoInteractions(mailSender);
    }

    @Test
    void unavailableSmsProviderRejectsAvailability() {

        doThrow(
                new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "SMS delivery is currently unavailable."
                )
        ).when(smsDeliveryService)
                .requireAvailable();

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.requireAvailable(
                                CustomerOtpChannel.MOBILE
                        )
                );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );

        verifyNoInteractions(mailSender);
    }

    @Test
    void nullChannelRejectsAvailabilityCheck() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.requireAvailable(null)
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = CustomerOtpPurpose.class,
            names = {
                    "EMAIL_REGISTRATION",
                    "EMAIL_LOGIN",
                    "PASSWORD_RESET"
            }
    )
    void supportedEmailPurposeUsesCorrectMessage(
            CustomerOtpPurpose purpose) {

        service.deliverOtp(
                CustomerOtpChannel.EMAIL,
                purpose,
                " Customer@Example.Test ",
                "012345"
        );

        ArgumentCaptor<SimpleMailMessage> captor =
                ArgumentCaptor.forClass(
                        SimpleMailMessage.class
                );

        verify(mailSender).send(captor.capture());

        SimpleMailMessage message =
                captor.getValue();

        assertEquals(
                "no-reply@example.test",
                message.getFrom()
        );

        assertArrayEquals(
                new String[]{"customer@example.test"},
                message.getTo()
        );

        String expectedSubject = switch (purpose) {

            case EMAIL_REGISTRATION ->
                    "Sangam Dairy - Email verification";

            case EMAIL_LOGIN ->
                    "Sangam Dairy - Login verification";

            case PASSWORD_RESET ->
                    "Sangam Dairy - Password reset";

            default -> throw new IllegalStateException();
        };

        String expectedAction = switch (purpose) {

            case EMAIL_REGISTRATION ->
                    "verify your email address";

            case EMAIL_LOGIN ->
                    "complete your login";

            case PASSWORD_RESET ->
                    "reset your password";

            default -> throw new IllegalStateException();
        };

        assertEquals(
                expectedSubject,
                message.getSubject()
        );

        assertNotNull(message.getText());

        assertTrue(
                message.getText().contains("012345")
        );

        assertTrue(
                message.getText().contains(expectedAction)
        );

        assertTrue(
                message.getText().contains("5 minutes")
        );

        assertTrue(
                message.getText().contains(
                        "Do not share this code"
                )
        );

        verifyNoInteractions(smsDeliveryService);
        verifyNoMoreInteractions(mailSender);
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
    void supportedMobilePurposeDelegatesToSms(
            CustomerOtpPurpose purpose) {

        service.deliverOtp(
                CustomerOtpChannel.MOBILE,
                purpose,
                "9000000082",
                "012345"
        );

        verify(smsDeliveryService).sendOtp(
                "+919000000082",
                "012345",
                purpose
        );

        verifyNoInteractions(mailSender);
        verifyNoMoreInteractions(smsDeliveryService);
    }

    @Test
    void mobileDeliveryDoesNotRequireEmailEnabled() {

        CustomerAuthOtpDeliveryService mobileOnlyService =
                new CustomerAuthOtpDeliveryService(
                        mailSender,
                        smsDeliveryService,
                        false,
                        ""
                );

        mobileOnlyService.deliverOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                "9000000082",
                "123456"
        );

        verify(smsDeliveryService).sendOtp(
                "+919000000082",
                "123456",
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        verifyNoInteractions(mailSender);
    }

    @ParameterizedTest
    @EnumSource(
            value = CustomerOtpPurpose.class,
            names = {
                    "MOBILE_REGISTRATION",
                    "MOBILE_LOGIN"
            }
    )
    void mobilePurposeCannotUseEmailChannel(
            CustomerOtpPurpose purpose) {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.deliverOtp(
                        CustomerOtpChannel.EMAIL,
                        purpose,
                        "customer@example.test",
                        "123456"
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = CustomerOtpPurpose.class,
            names = {
                    "EMAIL_REGISTRATION",
                    "EMAIL_LOGIN"
            }
    )
    void emailPurposeCannotUseMobileChannel(
            CustomerOtpPurpose purpose) {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.deliverOtp(
                        CustomerOtpChannel.MOBILE,
                        purpose,
                        "9000000082",
                        "123456"
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @Test
    void nullChannelRejectsDelivery() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.deliverOtp(
                        null,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        "customer@example.test",
                        "123456"
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @Test
    void nullPurposeRejectsDelivery() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.deliverOtp(
                        CustomerOtpChannel.EMAIL,
                        null,
                        "customer@example.test",
                        "123456"
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "12345",
            "1234567",
            "abcdef",
            "12345a",
            " 123456",
            "123456 "
    })
    void invalidOtpIsRejectedForBothChannels(
            String otp) {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.deliverOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        "customer@example.test",
                        otp
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.deliverOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        "9000000082",
                        otp
                )
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "invalid-email",
            "customer@",
            "@example.test",
            "customer name@example.test"
    })
    void invalidEmailDestinationIsRejected(
            String destination) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.deliverOtp(
                                CustomerOtpChannel.EMAIL,
                                CustomerOtpPurpose.EMAIL_LOGIN,
                                destination,
                                "123456"
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "1234567890",
            "900000008",
            "+449000000082",
            "90000abc82"
    })
    void invalidMobileDestinationIsRejected(
            String destination) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.deliverOtp(
                                CustomerOtpChannel.MOBILE,
                                CustomerOtpPurpose.MOBILE_LOGIN,
                                destination,
                                "123456"
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        verifyNoInteractions(
                mailSender,
                smsDeliveryService
        );
    }

    @Test
    void emailDeliveryFailureIsSanitized() {

        doThrow(
                new MailSendException(
                        "synthetic-sensitive-smtp-response"
                )
        ).when(mailSender)
                .send(any(SimpleMailMessage.class));

        assertEmailUnavailable(
                () -> service.deliverOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.PASSWORD_RESET,
                        "customer@example.test",
                        "123456"
                )
        );

        verify(mailSender, times(1))
                .send(any(SimpleMailMessage.class));

        verifyNoInteractions(smsDeliveryService);
        verifyNoMoreInteractions(mailSender);
    }

    @Test
    void smsDeliveryFailureDoesNotFallBackToEmail() {

        doThrow(
                new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "SMS delivery is currently unavailable."
                )
        ).when(smsDeliveryService).sendOtp(
                "+919000000082",
                "123456",
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.deliverOtp(
                                CustomerOtpChannel.MOBILE,
                                CustomerOtpPurpose.MOBILE_LOGIN,
                                "9000000082",
                                "123456"
                        )
                );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );

        verify(smsDeliveryService, times(1)).sendOtp(
                "+919000000082",
                "123456",
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        verifyNoInteractions(mailSender);
        verifyNoMoreInteractions(smsDeliveryService);
    }
}