package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.service.CustomerAuthOtpLockService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
@Transactional
class CustomerAccountSecurityIntegrationTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerAuthOtpLockService lockService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Customer createCustomer(
            String email,
            String phone,
            boolean active,
            boolean emailVerified,
            boolean mobileVerified) {

        Customer customer = new Customer();

        customer.setId(
                "TEST-" + UUID.randomUUID()
        );

        customer.setName("Security Test Customer");
        customer.setEmail(email);
        customer.setPhone(phone);
        customer.setActive(active);

        customer.setEmailVerified(emailVerified);
        customer.setMobileVerified(mobileVerified);

        if (emailVerified) {
            customer.setEmailVerifiedAt(Instant.now());
        }

        if (mobileVerified) {
            customer.setMobileVerifiedAt(Instant.now());
        }

        return customerRepository.saveAndFlush(customer);
    }

    @Test
    void activeVerifiedEmailCustomerCanBeFound() {

        Customer customer = createCustomer(
                "verified@example.test",
                "9000000001",
                true,
                true,
                false
        );

        Customer result = customerRepository
                .findActiveVerifiedCustomerByEmail(
                        "verified@example.test"
                )
                .orElseThrow();

        assertEquals(customer.getId(), result.getId());
    }

    @Test
    void emailLookupNormalizesStoredEmail() {

        Customer customer = createCustomer(
                " MixedCase@Example.Test ",
                "9000000002",
                true,
                true,
                false
        );

        Customer result = customerRepository
                .findActiveVerifiedCustomerByEmail(
                        "mixedcase@example.test"
                )
                .orElseThrow();

        assertEquals(customer.getId(), result.getId());
    }

    @Test
    void unverifiedEmailCustomerIsRejected() {

        createCustomer(
                "unverified@example.test",
                "9000000003",
                true,
                false,
                false
        );

        assertTrue(
                customerRepository
                        .findActiveVerifiedCustomerByEmail(
                                "unverified@example.test"
                        )
                        .isEmpty()
        );
    }

    @Test
    void inactiveVerifiedEmailCustomerIsRejected() {

        createCustomer(
                "inactive@example.test",
                "9000000004",
                false,
                true,
                false
        );

        assertTrue(
                customerRepository
                        .findActiveVerifiedCustomerByEmail(
                                "inactive@example.test"
                        )
                        .isEmpty()
        );
    }

    @Test
    void activeVerifiedMobileCustomerCanBeFound() {

        Customer customer = createCustomer(
                "mobile@example.test",
                "9000000005",
                true,
                false,
                true
        );

        Customer result = customerRepository
                .findActiveVerifiedCustomerByPhone(
                        "9000000005"
                )
                .orElseThrow();

        assertEquals(customer.getId(), result.getId());
    }

    @Test
    void unverifiedMobileCustomerIsRejected() {

        createCustomer(
                "unverified-mobile@example.test",
                "9000000006",
                true,
                false,
                false
        );

        assertTrue(
                customerRepository
                        .findActiveVerifiedCustomerByPhone(
                                "9000000006"
                        )
                        .isEmpty()
        );
    }

    @Test
    void inactiveVerifiedMobileCustomerIsRejected() {

        createCustomer(
                "inactive-mobile@example.test",
                "9000000007",
                false,
                false,
                true
        );

        assertTrue(
                customerRepository
                        .findActiveVerifiedCustomerByPhone(
                                "9000000007"
                        )
                        .isEmpty()
        );
    }

    @Test
    void customerAccountCanBeLockedAndUpdated() {

        Customer customer = createCustomer(
                "account-lock@example.test",
                "9000000008",
                true,
                true,
                true
        );

        Customer locked = customerRepository
                .findCustomerByIdForUpdate(
                        customer.getId()
                )
                .orElseThrow();

        assertEquals(0L, locked.getTokenVersion());

        locked.incrementTokenVersion();

        customerRepository.saveAndFlush(locked);

        Long tokenVersion = jdbcTemplate.queryForObject(
                """
                SELECT token_version
                FROM public.customers
                WHERE id = ?
                """,
                Long.class,
                customer.getId()
        );

        assertEquals(Long.valueOf(1L), tokenVersion);
    }

    @Test
    void unknownCustomerCannotBeLocked() {

        assertTrue(
                customerRepository
                        .findCustomerByIdForUpdate(
                                "TEST-" + UUID.randomUUID()
                        )
                        .isEmpty()
        );
    }

    @Test
    void normalizedEmailCountDetectsDuplicates() {

        createCustomer(
                "Duplicate@Example.Test",
                "9000000009",
                true,
                false,
                false
        );

        createCustomer(
                " duplicate@example.test ",
                "9000000010",
                true,
                false,
                false
        );

        assertEquals(
                2L,
                customerRepository.countByNormalizedEmail(
                        "duplicate@example.test"
                )
        );
    }

    @Test
    void existingMobileNumberIsDetected() {

        createCustomer(
                "existing-mobile@example.test",
                "9000000011",
                true,
                false,
                false
        );

        assertTrue(
                customerRepository.existsByPhone(
                        "9000000011"
                )
        );

        assertFalse(
                customerRepository.existsByPhone(
                        "9000000099"
                )
        );
    }

    @Test
    void emailDestinationLockIsNormalizedAndReusable() {

        String first = lockService.lockDestination(
                CustomerOtpChannel.EMAIL,
                " Lock@Example.Test "
        );

        String second = lockService.lockDestination(
                CustomerOtpChannel.EMAIL,
                "lock@example.test"
        );

        assertEquals("lock@example.test", first);
        assertEquals(first, second);

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.customer_auth_otp_locks
                WHERE channel = ?
                  AND destination = ?
                """,
                Long.class,
                "EMAIL",
                first
        );

        assertEquals(Long.valueOf(1L), count);
    }

    @Test
    void mobileDestinationLockIsNormalizedAndReusable() {

        String first = lockService.lockDestination(
                CustomerOtpChannel.MOBILE,
                "9000000012"
        );

        String second = lockService.lockDestination(
                CustomerOtpChannel.MOBILE,
                "+919000000012"
        );

        assertEquals("+919000000012", first);
        assertEquals(first, second);

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.customer_auth_otp_locks
                WHERE channel = ?
                  AND destination = ?
                """,
                Long.class,
                "MOBILE",
                first
        );

        assertEquals(Long.valueOf(1L), count);
    }

    @Test
    void databaseRejectsDuplicateVerifiedEmail() {

        createCustomer(
                "unique@example.test",
                "9000000013",
                true,
                true,
                false
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> createCustomer(
                        " UNIQUE@EXAMPLE.TEST ",
                        "9000000014",
                        true,
                        true,
                        false
                )
        );
    }

    @Test
    void databaseRejectsNegativeTokenVersion() {

        Customer customer = createCustomer(
                "token-version@example.test",
                "9000000015",
                true,
                false,
                false
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET token_version = -1
                        WHERE id = ?
                        """,
                        customer.getId()
                )
        );
    }

    @Test
    void databaseRejectsVerifiedEmailWithoutTimestamp() {

        Customer customer = createCustomer(
                "email-timestamp@example.test",
                "9000000016",
                true,
                false,
                false
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET email_verified = true
                        WHERE id = ?
                        """,
                        customer.getId()
                )
        );
    }

    @Test
    void databaseRejectsVerifiedMobileWithoutTimestamp() {

        Customer customer = createCustomer(
                "mobile-timestamp@example.test",
                "9000000017",
                true,
                false,
                false
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET mobile_verified = true
                        WHERE id = ?
                        """,
                        customer.getId()
                )
        );
    }
}