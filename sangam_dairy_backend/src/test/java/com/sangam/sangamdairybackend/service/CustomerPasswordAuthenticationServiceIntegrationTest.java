package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.CustomerPasswordLoginAttempt;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerPasswordLoginAttemptRepository;
import com.sangam.sangamdairybackend.service.CustomerPasswordAuthenticationService.PasswordLoginRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerPasswordAuthenticationServiceIntegrationTest {

    private static final String PHONE = "9000000100";

    private static final String PASSWORD =
            "PublicLoginPassword@2026";

    private static final String WRONG_PASSWORD =
            "IncorrectPassword@2026";

    @Autowired
    private CustomerPasswordAuthenticationService
            authenticationService;

    @Autowired
    private CustomerPasswordSecurityService
            passwordSecurityService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerPasswordLoginAttemptRepository
            attemptRepository;

    @Autowired
    @Qualifier("customerJwtDecoder")
    private JwtDecoder jwtDecoder;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;

    private String customerId;

    private String email;

    @BeforeEach
    void setUp() {

        transactionTemplate =
                new TransactionTemplate(transactionManager);

        transactionTemplate.setTimeout(20);

        email = "public-password-login-"
                + UUID.randomUUID()
                + "@example.test";

        assertFalse(
                customerRepository.existsByPhone(PHONE),
                "Test fixture phone is already in use."
        );

        customerId = transactionTemplate.execute(status -> {

            Customer customer = new Customer();

            customer.setName("Public Password Login Test");
            customer.setEmail(email);
            customer.setPhone(PHONE);
            customer.setActive(true);

            customer.setPassword(
                    passwordSecurityService
                            .encodeNewPassword(PASSWORD)
            );

            customer.setEmailVerified(true);
            customer.setEmailVerifiedAt(Instant.now());

            customer.setMobileVerified(true);
            customer.setMobileVerifiedAt(Instant.now());

            customer.setTokenVersion(0L);

            return customerRepository
                    .saveAndFlush(customer)
                    .getId();
        });

        assertNotNull(customerId);
    }

    @AfterEach
    void cleanUp() {

        if (customerId != null) {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customers
                    WHERE id = ?
                      AND phone = ?
                      AND email = ?
                    """,
                    customerId,
                    PHONE,
                    email
            );
        }
    }

    private CustomerLoginService.LoginResult emailLogin(
            String password) {

        return authenticationService.loginWithPassword(
                new PasswordLoginRequest(
                        CustomerOtpChannel.EMAIL,
                        email,
                        password
                )
        );
    }

    private CustomerLoginService.LoginResult mobileLogin(
            String password) {

        return authenticationService.loginWithPassword(
                new PasswordLoginRequest(
                        CustomerOtpChannel.MOBILE,
                        "+91" + PHONE,
                        password
                )
        );
    }

    private CustomerPasswordLoginAttempt attempt() {

        return attemptRepository
                .findById(customerId)
                .orElseThrow();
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

    private void updateCustomer(
            Consumer<Customer> updater) {

        transactionTemplate.executeWithoutResult(status -> {

            Customer customer =
                    customerRepository
                            .findCustomerByIdForUpdate(customerId)
                            .orElseThrow();

            updater.accept(customer);

            customerRepository.saveAndFlush(customer);
        });
    }

    @Test
    void verifiedEmailLoginReturnsValidJwt() {

        CustomerLoginService.LoginResult result =
                emailLogin(PASSWORD);

        assertTrue(result.success());
        assertEquals(customerId, result.customerId());
        assertEquals(email, result.email());
        assertEquals(PHONE, result.phone());
        assertEquals("Bearer", result.tokenType());
        assertEquals(3600L, result.expiresIn());

        Jwt jwt = jwtDecoder.decode(result.token());

        assertEquals(customerId, jwt.getSubject());

        assertEquals(
                "customer",
                jwt.getClaimAsString("scope")
        );

        assertEquals(
                0L,
                ((Number) jwt.getClaim("tokenVersion"))
                        .longValue()
        );
    }

    @Test
    void verifiedMobileLoginReturnsValidJwt() {

        CustomerLoginService.LoginResult result =
                mobileLogin(PASSWORD);

        assertTrue(result.success());

        assertEquals(
                customerId,
                jwtDecoder.decode(result.token())
                        .getSubject()
        );
    }

    @Test
    void wrongPasswordReturnsUnauthorizedAfterFailureCommit() {

        assertUnauthorized(
                () -> emailLogin(WRONG_PASSWORD)
        );

        assertEquals(
                1,
                attempt().getFailedAttempts()
        );

        assertNotNull(attempt().getLastFailedAt());
    }

    @Test
    void emailAndMobileFailuresShareCommittedCounter() {

        assertUnauthorized(
                () -> emailLogin(WRONG_PASSWORD)
        );

        assertUnauthorized(
                () -> mobileLogin(WRONG_PASSWORD)
        );

        assertEquals(
                2,
                attempt().getFailedAttempts()
        );
    }

    @Test
    void fifthFailureBlocksBothLoginChannels() {

        for (int i = 0; i < 4; i++) {

            assertUnauthorized(
                    () -> emailLogin(WRONG_PASSWORD)
            );
        }

        assertUnauthorized(
                () -> mobileLogin(WRONG_PASSWORD)
        );

        assertEquals(5, attempt().getFailedAttempts());

        Instant lockedUntil =
                attempt().getLockedUntil();

        assertNotNull(lockedUntil);

        assertTrue(
                lockedUntil.isAfter(Instant.now())
        );

        assertUnauthorized(
                () -> emailLogin(PASSWORD)
        );

        assertUnauthorized(
                () -> mobileLogin(PASSWORD)
        );

        assertEquals(5, attempt().getFailedAttempts());

        assertEquals(
                lockedUntil,
                attempt().getLockedUntil()
        );
    }

    @Test
    void successfulLoginCommitsFailureCounterReset() {

        assertUnauthorized(
                () -> emailLogin(WRONG_PASSWORD)
        );

        assertUnauthorized(
                () -> mobileLogin(WRONG_PASSWORD)
        );

        assertEquals(2, attempt().getFailedAttempts());

        assertTrue(
                mobileLogin(PASSWORD).success()
        );

        CustomerPasswordLoginAttempt record =
                attempt();

        assertEquals(0, record.getFailedAttempts());
        assertNull(record.getWindowStartedAt());
        assertNull(record.getLastFailedAt());
        assertNull(record.getLockedUntil());
    }

    @Test
    void unknownEmailReturnsGenericUnauthorized() {

        assertUnauthorized(
                () -> authenticationService.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                "unknown-" + UUID.randomUUID()
                                        + "@example.test",
                                PASSWORD
                        )
                )
        );

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void inactiveAccountReturnsGenericUnauthorized() {

        updateCustomer(customer ->
                customer.setActive(false)
        );

        assertUnauthorized(
                () -> emailLogin(PASSWORD)
        );

        assertUnauthorized(
                () -> mobileLogin(PASSWORD)
        );

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void unverifiedEmailCannotAuthenticate() {

        updateCustomer(customer -> {

            customer.setEmailVerified(false);
            customer.setEmailVerifiedAt(null);
        });

        assertUnauthorized(
                () -> emailLogin(PASSWORD)
        );

        assertFalse(
                attemptRepository.existsById(customerId)
        );

        CustomerLoginService.LoginResult result =
                mobileLogin(PASSWORD);

        assertTrue(result.success());
        assertNull(result.email());
    }

    @Test
    void unverifiedMobileCannotAuthenticate() {

        updateCustomer(customer -> {

            customer.setMobileVerified(false);
            customer.setMobileVerifiedAt(null);
        });

        assertUnauthorized(
                () -> mobileLogin(PASSWORD)
        );

        assertFalse(
                attemptRepository.existsById(customerId)
        );

        CustomerLoginService.LoginResult result =
                emailLogin(PASSWORD);

        assertTrue(result.success());
        assertNull(result.phone());

        assertNull(
                jwtDecoder.decode(result.token())
                        .getClaimAsString("phone")
        );
    }

    @Test
    void nullPasswordReturnsUnauthorizedAndCommitsFailure() {

        assertUnauthorized(
                () -> emailLogin(null)
        );

        assertEquals(
                1,
                attempt().getFailedAttempts()
        );
    }

    @Test
    void existingTransactionRejectsPublicAuthentication() {

        transactionTemplate.executeWithoutResult(status -> {

            assertThrows(
                    IllegalTransactionStateException.class,
                    () -> emailLogin(WRONG_PASSWORD)
            );

            status.setRollbackOnly();
        });

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void successfulResultDoesNotExposeTokenInToString() {

        CustomerLoginService.LoginResult result =
                emailLogin(PASSWORD);

        assertEquals(
                "LoginResult[REDACTED]",
                result.toString()
        );

        assertFalse(
                result.toString().contains(result.token())
        );

        assertFalse(
                result.toString().contains(email)
        );
    }
}
