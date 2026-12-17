package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.service.CustomerPasswordAuthenticationService.PasswordLoginRequest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerPasswordAuthenticationServiceTest {

    private static final String EMAIL =
            "customer@example.test";

    private static final String MOBILE =
            "+919000000098";

    private static final String PASSWORD =
            "TestPassword123!";

    private CustomerPasswordAuthenticationTransactionService
            transactionService;

    private CustomerPasswordAuthenticationService service;

    @BeforeEach
    void setUp() {

        transactionService = mock(
                CustomerPasswordAuthenticationTransactionService.class
        );

        service = new CustomerPasswordAuthenticationService(
                transactionService
        );
    }

    @Test
    void successfulEmailLoginReturnsTransactionResult() {

        CustomerLoginService.LoginResult expected =
                mock(CustomerLoginService.LoginResult.class);

        when(transactionService.authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                PASSWORD
        )).thenReturn(Optional.of(expected));

        CustomerLoginService.LoginResult actual =
                service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                PASSWORD
                        )
                );

        assertSame(expected, actual);

        verify(transactionService).authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                PASSWORD
        );
    }

    @Test
    void successfulMobileLoginReturnsTransactionResult() {

        CustomerLoginService.LoginResult expected =
                mock(CustomerLoginService.LoginResult.class);

        when(transactionService.authenticate(
                CustomerOtpChannel.MOBILE,
                MOBILE,
                PASSWORD
        )).thenReturn(Optional.of(expected));

        assertSame(
                expected,
                service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.MOBILE,
                                MOBILE,
                                PASSWORD
                        )
                )
        );

        verify(transactionService).authenticate(
                CustomerOtpChannel.MOBILE,
                MOBILE,
                PASSWORD
        );
    }

    @Test
    void nullRequestReturnsUnauthorized() {

        assertUnauthorized(
                () -> service.loginWithPassword(null)
        );

        verifyNoInteractions(transactionService);
    }

    @Test
    void rejectedEmailLoginReturnsUnauthorized() {

        when(transactionService.authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                PASSWORD
        )).thenReturn(Optional.empty());

        assertUnauthorized(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                PASSWORD
                        )
                )
        );
    }

    @Test
    void rejectedMobileLoginReturnsUnauthorized() {

        when(transactionService.authenticate(
                CustomerOtpChannel.MOBILE,
                MOBILE,
                PASSWORD
        )).thenReturn(Optional.empty());

        assertUnauthorized(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.MOBILE,
                                MOBILE,
                                PASSWORD
                        )
                )
        );
    }

    @Test
    void nullChannelRejectionReturnsUnauthorized() {

        when(transactionService.authenticate(
                null,
                EMAIL,
                PASSWORD
        )).thenReturn(Optional.empty());

        assertUnauthorized(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                null,
                                EMAIL,
                                PASSWORD
                        )
                )
        );
    }

    @Test
    void nullDestinationRejectionReturnsUnauthorized() {

        when(transactionService.authenticate(
                CustomerOtpChannel.EMAIL,
                null,
                PASSWORD
        )).thenReturn(Optional.empty());

        assertUnauthorized(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                null,
                                PASSWORD
                        )
                )
        );
    }

    @Test
    void nullPasswordRejectionReturnsUnauthorized() {

        when(transactionService.authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                null
        )).thenReturn(Optional.empty());

        assertUnauthorized(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                null
                        )
                )
        );
    }

    @Test
    void passwordWhitespaceIsNotModified() {

        String originalPassword = " " + PASSWORD + " ";

        when(transactionService.authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                originalPassword
        )).thenReturn(Optional.empty());

        assertUnauthorized(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                originalPassword
                        )
                )
        );

        verify(transactionService).authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                originalPassword
        );
    }

    @Test
    void databaseFailureReturnsSanitizedServiceUnavailable() {

        when(transactionService.authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                PASSWORD
        )).thenThrow(
                new DataAccessResourceFailureException(
                        "Sensitive database diagnostic"
                )
        );

        assertServiceUnavailable(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                PASSWORD
                        )
                )
        );
    }

    @Test
    void transactionFailureReturnsSanitizedServiceUnavailable() {

        when(transactionService.authenticate(
                CustomerOtpChannel.EMAIL,
                EMAIL,
                PASSWORD
        )).thenThrow(
                new TransactionSystemException(
                        "Sensitive transaction diagnostic"
                )
        );

        assertServiceUnavailable(
                () -> service.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                PASSWORD
                        )
                )
        );
    }

    @Test
    void requestToStringDoesNotExposeSensitiveInformation() {

        PasswordLoginRequest request =
                new PasswordLoginRequest(
                        CustomerOtpChannel.EMAIL,
                        EMAIL,
                        PASSWORD
                );

        assertEquals(
                "PasswordLoginRequest[REDACTED]",
                request.toString()
        );

        assertFalse(request.toString().contains(EMAIL));
        assertFalse(request.toString().contains(PASSWORD));
    }

    @Test
    void publicAuthenticationRequiresNoExistingTransaction()
            throws NoSuchMethodException {

        Transactional annotation =
                CustomerPasswordAuthenticationService.class
                        .getMethod(
                                "loginWithPassword",
                                PasswordLoginRequest.class
                        )
                        .getAnnotation(Transactional.class);

        assertNotNull(annotation);

        assertEquals(
                Propagation.NEVER,
                annotation.propagation()
        );
    }

    private void assertUnauthorized(Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode()
        );

        assertEquals(
                "Invalid credentials.",
                exception.getReason()
        );

        assertNull(exception.getCause());
    }

    private void assertServiceUnavailable(Runnable operation) {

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
                "Authentication service is temporarily unavailable.",
                exception.getReason()
        );

        assertNull(exception.getCause());

        assertFalse(
                exception.getMessage().contains("Sensitive")
        );
    }
}
