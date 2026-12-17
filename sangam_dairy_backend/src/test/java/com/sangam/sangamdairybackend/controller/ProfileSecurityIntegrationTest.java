package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Address;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.AddressRepository;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.service.CustomerJwtService;
import com.sangam.sangamdairybackend.service.CustomerPasswordSecurityService;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import java.sql.SQLException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class ProfileSecurityIntegrationTest {

    private static final String PHONE_A = "9000000103";

    private static final String PHONE_B = "9000000104";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private CustomerJwtService jwtService;

    @Autowired
    private CustomerPasswordSecurityService passwordSecurityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Customer customerA;

    private Customer customerB;

    private Address addressA;

    private Address addressB;

    private String tokenA;

    private String tokenB;

    @BeforeEach
    void setUp() {

        customerA = null;
        customerB = null;

        assertTrue(
                customerRepository.findByPhone(PHONE_A).isEmpty(),
                "Customer A test phone must be unused."
        );

        assertTrue(
                customerRepository.findByPhone(PHONE_B).isEmpty(),
                "Customer B test phone must be unused."
        );

        customerA = createCustomer(
                "Profile Test Customer A",
                PHONE_A
        );

        customerB = createCustomer(
                "Profile Test Customer B",
                PHONE_B
        );

        tokenA = jwtService.generateToken(customerA);

        tokenB = jwtService.generateToken(customerB);

        addressA = createAddress(
                customerA,
                "Test Address A"
        );

        addressB = createAddress(
                customerB,
                "Test Address B"
        );
    }

    private Customer createCustomer(
            String name,
            String phone) {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        Customer customer = new Customer();

        customer.setName(name);
        customer.setPhone(phone);

        customer.setEmail(
                "profile-test-" + UUID.randomUUID()
                        + "@example.test"
        );

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "ProfileTestPassword@2026"
                )
        );

        customer.setActive(true);
        customer.setTotalOrders(0);
        customer.setTotalSpent(0.0);

        customer.setMobileVerified(true);
        customer.setMobileVerifiedAt(now);

        customer.setEmailVerified(true);
        customer.setEmailVerifiedAt(now);

        customer.setTokenVersion(0L);
        customer.setPasswordChangedAt(now);

        return customerRepository.saveAndFlush(customer);
    }

    private Address createAddress(
            Customer customer,
            String addressLine) {

        Address address = new Address();

        address.setCustomerKey(customer.getId());
        address.setFullName(customer.getName());
        address.setPhone(customer.getPhone());
        address.setAddressLine(addressLine);
        address.setCity("Test City");
        address.setPincode("520001");
        address.setDefaultAddress(false);

        return addressRepository.saveAndFlush(address);
    }

    @AfterEach
    void cleanUp() {

        deleteFixture(customerA);
        deleteFixture(customerB);
    }

    private void deleteFixture(Customer customer) {

        if (customer == null
                || customer.getId() == null) {

            return;
        }

        jdbcTemplate.update(
                """
                DELETE FROM public.addresses
                WHERE customer_key = ?
                """,
                customer.getId()
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.customers
                WHERE id = ?
                  AND phone = ?
                  AND email = ?
                """,
                customer.getId(),
                customer.getPhone(),
                customer.getEmail()
        );
    }


    @Test
    void databaseRejectsAddressForNonexistentCustomer() {

        String missingCustomerId = UUID.randomUUID().toString();

        assertDatabaseViolation(
                "23503",
                "fk_addresses_customer",
                () -> jdbcTemplate.update(
                        """
                        INSERT INTO public.addresses (
                            customer_key,
                            full_name,
                            phone,
                            address_line,
                            default_address
                        )
                        VALUES (?, ?, ?, ?, false)
                        """,
                        missingCustomerId,
                        "Database Test Recipient",
                        "9000000105",
                        "Invalid Ownership Test"
                )
        );

        assertAddressOwnershipUnchanged();
    }

    @Test
    void databaseRejectsChangingAddressToNonexistentCustomer() {

        assertDatabaseViolation(
                "23503",
                "fk_addresses_customer",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.addresses
                        SET customer_key = ?
                        WHERE id = ?
                        """,
                        UUID.randomUUID().toString(),
                        addressA.getId()
                )
        );

        assertAddressOwnershipUnchanged();
    }

    @Test
    void databaseRejectsEmptyAddressCustomerKey() {

        assertDatabaseViolation(
                "23514",
                "ck_addresses_customer_key_not_blank",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.addresses
                        SET customer_key = ''
                        WHERE id = ?
                        """,
                        addressA.getId()
                )
        );

        assertAddressOwnershipUnchanged();
    }

    @Test
    void databaseRejectsWhitespaceAddressCustomerKey() {

        assertDatabaseViolation(
                "23514",
                "ck_addresses_customer_key_not_blank",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.addresses
                        SET customer_key = ?
                        WHERE id = ?
                        """,
                        " \t\n\r\f",
                        addressA.getId()
                )
        );

        assertAddressOwnershipUnchanged();
    }

    @Test
    void databaseRejectsNullAddressCustomerKey() {

        assertDatabaseViolation(
                "23502",
                null,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.addresses
                        SET customer_key = NULL
                        WHERE id = ?
                        """,
                        addressA.getId()
                )
        );

        assertAddressOwnershipUnchanged();
    }

    @Test
    void databaseRejectsDeletingCustomerWithAddress() {

        assertDatabaseViolation(
                "23001",
                "fk_addresses_customer",
                () -> jdbcTemplate.update(
                        """
                        DELETE FROM public.customers
                        WHERE id = ?
                        """,
                        customerA.getId()
                )
        );

        assertTrue(
                customerRepository.existsById(
                        customerA.getId()
                )
        );

        assertAddressOwnershipUnchanged();
    }

    @Test
    void databaseRejectsChangingCustomerIdWithAddress() {

        String replacementId = UUID.randomUUID().toString();

        assertDatabaseViolation(
                "23001",
                "fk_addresses_customer",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET id = ?
                        WHERE id = ?
                        """,
                        replacementId,
                        customerA.getId()
                )
        );

        assertTrue(
                customerRepository.existsById(
                        customerA.getId()
                )
        );

        assertFalse(
                customerRepository.existsById(
                        replacementId
                )
        );

        assertAddressOwnershipUnchanged();
    }

    @Test
    void databaseAllowsDeletingCustomerAfterAddressRemoval() {

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        DELETE FROM public.addresses
                        WHERE id = ?
                          AND customer_key = ?
                        """,
                        addressA.getId(),
                        customerA.getId()
                )
        );

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        DELETE FROM public.customers
                        WHERE id = ?
                        """,
                        customerA.getId()
                )
        );

        assertFalse(
                customerRepository.existsById(
                        customerA.getId()
                )
        );

        assertFalse(
                addressRepository.existsById(
                        addressA.getId()
                )
        );

        assertTrue(
                customerRepository.existsById(
                        customerB.getId()
                )
        );

        assertTrue(
                addressRepository.existsById(
                        addressB.getId()
                )
        );
    }

    private void assertAddressOwnershipUnchanged() {

        Address storedAddressA = addressRepository
                .findById(addressA.getId())
                .orElseThrow();

        Address storedAddressB = addressRepository
                .findById(addressB.getId())
                .orElseThrow();

        assertEquals(
                customerA.getId(),
                storedAddressA.getCustomerKey()
        );

        assertEquals(
                customerB.getId(),
                storedAddressB.getCustomerKey()
        );

        assertEquals(
                1,
                addressRepository.findByCustomerKey(
                        customerA.getId()
                ).size()
        );

        assertEquals(
                1,
                addressRepository.findByCustomerKey(
                        customerB.getId()
                ).size()
        );
    }

    private void assertDatabaseViolation(
            String expectedSqlState,
            String expectedConstraint,
            Runnable operation) {

        DataIntegrityViolationException exception =
                assertThrows(
                        DataIntegrityViolationException.class,
                        operation::run
                );

        Throwable cause = exception;

        SQLException sqlException = null;

        while (cause != null) {

            if (cause instanceof SQLException candidate
                    && expectedSqlState.equals(
                            candidate.getSQLState()
                    )) {

                sqlException = candidate;
                break;
            }

            cause = cause.getCause();
        }

        StringBuilder diagnostics = new StringBuilder();

        Throwable diagnosticCause = exception;

        java.util.Set<Throwable> visited =
                java.util.Collections.newSetFromMap(
                        new java.util.IdentityHashMap<>()
                );

        while (diagnosticCause != null
                && visited.add(diagnosticCause)) {

            diagnostics.append("\nException type: ")
                    .append(diagnosticCause.getClass().getName());

            if (diagnosticCause instanceof SQLException candidate) {

                diagnostics.append("\nActual SQLSTATE: ")
                        .append(candidate.getSQLState());

                if (candidate instanceof org.postgresql.util.PSQLException pgException
                        && pgException.getServerErrorMessage() != null) {

                    diagnostics.append("\nConstraint: ")
                            .append(pgException.getServerErrorMessage()
                                    .getConstraint());

                    diagnostics.append("\nDatabase message: ")
                            .append(pgException.getServerErrorMessage()
                                    .getMessage());
                }
            }

            diagnosticCause = diagnosticCause.getCause();
        }

        assertNotNull(
                sqlException,
                "Expected SQLSTATE " + expectedSqlState
                        + diagnostics
        );

        assertEquals(
                expectedSqlState,
                sqlException.getSQLState()
        );

        if (expectedConstraint != null) {

            assertTrue(
                    sqlException.getMessage()
                            .contains(expectedConstraint),
                    "Expected constraint " + expectedConstraint
            );
        }
    }

    private String bearer(String token) {

        return "Bearer " + token;
    }

    private ObjectNode addressRequest() {

        ObjectNode request =
                objectMapper.createObjectNode();

        request.put("fullName", "Test Recipient");
        request.put("phone", "9000000105");
        request.put("addressLine", "New Test Address");
        request.put("city", "Test City");
        request.put("pincode", "520001");
        request.put("defaultAddress", false);

        return request;
    }

    @Test
    void customerCanViewOwnProfile() throws Exception {

        mockMvc.perform(
                get("/api/customers/{id}", customerA.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(customerA.getId()))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void customerCannotViewAnotherProfile() throws Exception {

        mockMvc.perform(
                get("/api/customers/{id}", customerB.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void unauthenticatedProfileRequestIsRejected() throws Exception {

        mockMvc.perform(
                get("/api/customers/{id}", customerA.getId())
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCanListOwnAddresses() throws Exception {

        mockMvc.perform(
                get("/api/addresses")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].customerKey")
                        .value(customerA.getId()))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void customerCanSupplyMatchingCustomerKey() throws Exception {

        mockMvc.perform(
                get("/api/addresses")
                        .param("customerKey", customerA.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].customerKey")
                        .value(customerA.getId()));
    }

    @Test
    void customerCannotListAnotherCustomersAddresses()
            throws Exception {

        mockMvc.perform(
                get("/api/addresses")
                        .param("customerKey", customerB.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isForbidden());
    }

    @Test
    void secondCustomerReceivesOnlyOwnAddresses()
            throws Exception {

        mockMvc.perform(
                get("/api/addresses")
                        .header("Authorization", bearer(tokenB))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].customerKey")
                        .value(customerB.getId()));
    }

    @Test
    void customerCanCreateOwnAddress() throws Exception {

        mockMvc.perform(
                post("/api/addresses")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressRequest().toString())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerKey")
                        .value(customerA.getId()))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));

        assertEquals(
                2,
                addressRepository.findByCustomerKey(
                        customerA.getId()
                ).size()
        );
    }

    @Test
    void customerCannotCreateAddressForAnotherCustomer()
            throws Exception {

        ObjectNode request = addressRequest();

        request.put("customerKey", customerB.getId());

        mockMvc.perform(
                post("/api/addresses")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isForbidden());

        assertEquals(
                1,
                addressRepository.findByCustomerKey(
                        customerA.getId()
                ).size()
        );

        assertEquals(
                1,
                addressRepository.findByCustomerKey(
                        customerB.getId()
                ).size()
        );
    }

    @Test
    void suppliedAddressIdCannotOverwriteExistingAddress()
            throws Exception {

        ObjectNode request = addressRequest();

        request.put("id", addressB.getId());

        mockMvc.perform(
                post("/api/addresses")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerKey")
                        .value(customerA.getId()));

        Address unchanged = addressRepository
                .findById(addressB.getId())
                .orElseThrow();

        assertEquals(
                customerB.getId(),
                unchanged.getCustomerKey()
        );

        assertEquals(
                "Test Address B",
                unchanged.getAddressLine()
        );

        assertEquals(
                2,
                addressRepository.findByCustomerKey(
                        customerA.getId()
                ).size()
        );
    }

    @Test
    void customerCanDeleteOwnAddress() throws Exception {

        mockMvc.perform(
                delete("/api/addresses/{id}", addressA.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));

        assertFalse(
                addressRepository.existsById(addressA.getId())
        );

        assertTrue(
                addressRepository.existsById(addressB.getId())
        );
    }

    @Test
    void customerCannotDeleteAnotherCustomersAddress()
            throws Exception {

        mockMvc.perform(
                delete("/api/addresses/{id}", addressB.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound());

        assertTrue(
                addressRepository.existsById(addressB.getId())
        );
    }

    @Test
    void deletingNonexistentAddressReturnsNotFound()
            throws Exception {

        mockMvc.perform(
                delete("/api/addresses/{id}", Long.MAX_VALUE)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidAddressIdIsRejected() throws Exception {

        mockMvc.perform(
                delete("/api/addresses/{id}", 0)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankRequiredAddressFieldIsRejected()
            throws Exception {

        ObjectNode request = addressRequest();

        request.put("fullName", " ");

        mockMvc.perform(
                post("/api/addresses")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isBadRequest());

        assertEquals(
                1,
                addressRepository.findByCustomerKey(
                        customerA.getId()
                ).size()
        );
    }

    @Test
    void oversizedAddressLineIsRejected() throws Exception {

        ObjectNode request = addressRequest();

        request.put("addressLine", "A".repeat(501));

        mockMvc.perform(
                post("/api/addresses")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedAddressListingIsRejected()
            throws Exception {

        mockMvc.perform(
                get("/api/addresses")
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedAddressCreationIsRejected()
            throws Exception {

        mockMvc.perform(
                post("/api/addresses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressRequest().toString())
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedAddressDeletionIsRejected()
            throws Exception {

        mockMvc.perform(
                delete("/api/addresses/{id}", addressA.getId())
        )
                .andExpect(status().isUnauthorized());

        assertTrue(
                addressRepository.existsById(addressA.getId())
        );
    }

    @Test
    void invalidJwtIsRejected() throws Exception {

        mockMvc.perform(
                get("/api/addresses")
                        .header(
                                "Authorization",
                                "Bearer invalid-token"
                        )
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void revokedJwtIsRejected() throws Exception {

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET token_version = token_version + 1
                WHERE id = ?
                """,
                customerA.getId()
        );

        mockMvc.perform(
                get("/api/addresses")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unsupportedAddressUpdateIsRejected()
            throws Exception {

        mockMvc.perform(
                put("/api/addresses/{id}", addressA.getId())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressRequest().toString())
        )
                .andExpect(status().isForbidden());
    }

    @Test
    void legacyCustomerListingRemainsBlocked()
            throws Exception {

        mockMvc.perform(
                get("/api/customers")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isForbidden());
    }

    @Test
    void legacyCustomerCreationRemainsBlocked()
            throws Exception {

        mockMvc.perform(
                post("/api/customers")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isForbidden());
    }
}