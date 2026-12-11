package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.EmailOtpRepository;
import com.sangam.sangamdairybackend.service.CustomerJwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private EmailOtpRepository emailOtpRepository;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerJwtService customerJwtService;

    @InjectMocks
    private AuthController authController;

    private BCryptPasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder();
    }

    @Test
    void registrationShouldStoreBcryptPassword() {
        AuthController.RegisterRequest request =
                new AuthController.RegisterRequest();

        request.setName("Test Customer");
        request.setEmail("test@example.com");
        request.setPhone("9000000001");
        request.setPassword("Test@12345");

        when(customerRepository.findByPhone("9000000001"))
                .thenReturn(Optional.empty());

        when(customerRepository.save(any(Customer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ResponseEntity<Map<String, Object>> response =
                authController.register(request);

        ArgumentCaptor<Customer> captor =
                ArgumentCaptor.forClass(Customer.class);

        verify(customerRepository).save(captor.capture());

        String storedPassword = captor.getValue().getPassword();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotEquals("Test@12345", storedPassword);
        assertTrue(encoder.matches("Test@12345", storedPassword));
        assertEquals(60, storedPassword.length());
    }

    @Test
    void loginShouldSucceedWithCorrectBcryptPassword() {
        Customer customer = new Customer();
        customer.setName("Test Customer");
        customer.setPhone("9000000001");
        customer.setPassword(encoder.encode("Test@12345"));

        when(customerRepository.findByPhone("9000000001"))
                .thenReturn(Optional.of(customer));

        when(customerJwtService.generateToken(customer))
                .thenReturn("test-jwt-token");

        when(customerJwtService.getTokenValiditySeconds())
                .thenReturn(3600L);

        AuthController.PasswordLoginRequest request =
                new AuthController.PasswordLoginRequest();

        request.setPhone("9000000001");
        request.setPassword("Test@12345");

        ResponseEntity<Map<String, Object>> response =
                authController.loginPassword(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("test-jwt-token", response.getBody().get("token"));

        verify(customerJwtService).generateToken(customer);
        verify(customerRepository, never()).save(any(Customer.class));
    }

    @Test
    void loginShouldRejectIncorrectPassword() {
        Customer customer = new Customer();
        customer.setPhone("9000000001");
        customer.setPassword(encoder.encode("Correct@123"));

        when(customerRepository.findByPhone("9000000001"))
                .thenReturn(Optional.of(customer));

        AuthController.PasswordLoginRequest request =
                new AuthController.PasswordLoginRequest();

        request.setPhone("9000000001");
        request.setPassword("Wrong@123");

        ResponseEntity<Map<String, Object>> response =
                authController.loginPassword(request);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());

        verify(customerJwtService, never()).generateToken(any());
        verify(customerRepository, never()).save(any(Customer.class));
    }

    @Test
    void successfulLegacyPasswordLoginShouldUpgradeToBcrypt() {
        Customer customer = new Customer();
        customer.setPhone("9000000001");
        customer.setPassword("Legacy@123");

        when(customerRepository.findByPhone("9000000001"))
                .thenReturn(Optional.of(customer));

        when(customerJwtService.generateToken(customer))
                .thenReturn("legacy-test-token");

        when(customerJwtService.getTokenValiditySeconds())
                .thenReturn(3600L);

        AuthController.PasswordLoginRequest request =
                new AuthController.PasswordLoginRequest();

        request.setPhone("9000000001");
        request.setPassword("Legacy@123");

        ResponseEntity<Map<String, Object>> response =
                authController.loginPassword(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());

        ArgumentCaptor<Customer> captor =
                ArgumentCaptor.forClass(Customer.class);

        verify(customerRepository).save(captor.capture());

        String upgradedPassword = captor.getValue().getPassword();

        assertNotEquals("Legacy@123", upgradedPassword);
        assertTrue(encoder.matches("Legacy@123", upgradedPassword));
    }
}
