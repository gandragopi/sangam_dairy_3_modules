package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.service.CustomerAuthOtpService;
import com.sangam.sangamdairybackend.service.CustomerAuthOtpTransactionService;
import com.sangam.sangamdairybackend.service.CustomerRegistrationService;
import com.sangam.sangamdairybackend.service.CustomerLoginService;
import com.sangam.sangamdairybackend.service.CustomerPasswordAuthenticationService;
import com.sangam.sangamdairybackend.service.CustomerPasswordResetService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthControllerTest {

    private static final String EMAIL =
            "customer@example.test";

    private static final String MOBILE =
            "+919000000001";

    private static final String PASSWORD =
            "TestPassword@2026";

    private static final String TOKEN =
            "A".repeat(43);

    private static final UUID CHALLENGE_ID =
            UUID.randomUUID();

    private CustomerAuthOtpService otpService;

    private CustomerRegistrationService registrationService;

    private CustomerLoginService loginService;

    private CustomerPasswordAuthenticationService
            passwordAuthenticationService;

    private CustomerPasswordResetService passwordResetService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {

        otpService = mock(CustomerAuthOtpService.class);

        registrationService =
                mock(CustomerRegistrationService.class);

        loginService = mock(CustomerLoginService.class);

        passwordAuthenticationService =
                mock(CustomerPasswordAuthenticationService.class);

        passwordResetService =
                mock(CustomerPasswordResetService.class);

        mvc = MockMvcBuilders.standaloneSetup(
                new AuthController(
                        otpService,
                        registrationService,
                        loginService,
                        passwordAuthenticationService,
                        passwordResetService
                )
        ).build();
    }

    private CustomerAuthOtpService.OtpRequestResult otpResult() {

        return new CustomerAuthOtpService.OtpRequestResult(
                true,
                CHALLENGE_ID,
                "If the request is eligible, a verification code will be sent.",
                300,
                60
        );
    }

    private CustomerLoginService.LoginResult loginResult() {

        return new CustomerLoginService.LoginResult(
                true,
                "CUST-TEST",
                "Test Customer",
                EMAIL,
                "9000000001",
                "test-jwt",
                "Bearer",
                3600L,
                "Login successful."
        );
    }

    @Test
    void emailOtpRequestDelegatesToSecureService()
            throws Exception {

        when(otpService.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                EMAIL
        )).thenReturn(otpResult());

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"EMAIL",
                          "purpose":"EMAIL_REGISTRATION",
                          "destination":"customer@example.test"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.challengeId")
                        .value(CHALLENGE_ID.toString()))
                .andExpect(jsonPath("$.expiresInSeconds").value(300))
                .andExpect(jsonPath("$.resendAfterSeconds").value(60))
                .andExpect(jsonPath("$.otp").doesNotExist());

        verify(otpService).requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                EMAIL
        );
    }

    @Test
    void mobileOtpRequestDelegatesToSecureService()
            throws Exception {

        when(otpService.requestOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                MOBILE
        )).thenReturn(otpResult());

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"MOBILE",
                          "purpose":"MOBILE_LOGIN",
                          "destination":"+919000000001"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.otp").doesNotExist());

        verify(otpService).requestOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                MOBILE
        );
    }

    @Test
    void verifyOtpReturnsVerificationToken()
            throws Exception {

        when(otpService.verifyOtp(
                CHALLENGE_ID,
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                EMAIL,
                "123456"
        )).thenReturn(
                new CustomerAuthOtpTransactionService.VerificationResult(
                        true,
                        CHALLENGE_ID,
                        TOKEN,
                        Instant.now().plusSeconds(600)
                )
        );

        mvc.perform(post("/api/auth/verify-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "challengeId":"%s",
                          "channel":"EMAIL",
                          "purpose":"EMAIL_REGISTRATION",
                          "destination":"%s",
                          "otp":"123456"
                        }
                        """.formatted(CHALLENGE_ID, EMAIL)))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.verificationToken").value(TOKEN))
                .andExpect(jsonPath("$.verificationTokenExpiresAt").exists())
                .andExpect(jsonPath("$.otp").doesNotExist());
    }

    @Test
    void registrationDelegatesBothVerificationProofs()
            throws Exception {

        when(registrationService.register(any()))
                .thenReturn(
                        new CustomerRegistrationService.RegistrationResult(
                                true,
                                "CUST-TEST",
                                true,
                                true,
                                "Registration successful."
                        )
                );

        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "registrationChannel":"EMAIL",
                          "name":"Test Customer",
                          "email":"%s",
                          "mobileNumber":"9000000001",
                          "password":"%s",
                          "emailChallengeId":"%s",
                          "emailVerificationToken":"%s",
                          "mobileChallengeId":"%s",
                          "mobileVerificationToken":"%s"
                        }
                        """.formatted(
                                EMAIL,
                                PASSWORD,
                                CHALLENGE_ID,
                                TOKEN,
                                CHALLENGE_ID,
                                TOKEN
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.mobileVerified").value(true))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.token").doesNotExist());

        verify(registrationService).register(
                argThat(request ->
                        request.registrationChannel()
                                == CustomerOtpChannel.EMAIL
                        && TOKEN.equals(request.emailVerificationToken())
                        && TOKEN.equals(request.mobileVerificationToken())
                        && PASSWORD.equals(request.password())
                )
        );
    }

    @Test
    void registrationFailureDoesNotExposeInternalReason()
            throws Exception {

        when(registrationService.register(any()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Sensitive internal validation detail"
                ));

        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "name":"Test Customer",
                          "password":"TestPassword@2026"
                        }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("Invalid authentication request."));
    }

    @Test
    void emailPasswordLoginReturnsBearerToken()
            throws Exception {

        when(passwordAuthenticationService.loginWithPassword(any()))
                .thenReturn(loginResult());

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"EMAIL",
                          "destination":"%s",
                          "password":"%s"
                        }
                        """.formatted(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.token").value("test-jwt"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.password").doesNotExist());

        verify(passwordAuthenticationService).loginWithPassword(
                new CustomerPasswordAuthenticationService
                        .PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                PASSWORD
                        )
        );
    }

    @Test
    void mobilePasswordLoginDelegatesCorrectChannel()
            throws Exception {

        when(passwordAuthenticationService.loginWithPassword(any()))
                .thenReturn(loginResult());

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"MOBILE",
                          "destination":"+919000000001",
                          "password":"TestPassword@2026"
                        }
                        """))
                .andExpect(status().isOk());

        verify(passwordAuthenticationService).loginWithPassword(
                new CustomerPasswordAuthenticationService
                        .PasswordLoginRequest(
                                CustomerOtpChannel.MOBILE,
                                MOBILE,
                                PASSWORD
                        )
        );
    }

    @Test
    void legacyPhoneLoginRequestRemainsCompatible()
            throws Exception {

        when(passwordAuthenticationService.loginWithPassword(any()))
                .thenReturn(loginResult());

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "phone":"9000000001",
                          "password":"TestPassword@2026"
                        }
                        """))
                .andExpect(status().isOk());

        verify(passwordAuthenticationService).loginWithPassword(
                new CustomerPasswordAuthenticationService
                        .PasswordLoginRequest(
                                CustomerOtpChannel.MOBILE,
                                "9000000001",
                                PASSWORD
                        )
        );
    }

    @Test
    void legacyEmailLoginRequestRemainsCompatible()
            throws Exception {

        when(passwordAuthenticationService.loginWithPassword(any()))
                .thenReturn(loginResult());

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "phone":"customer@example.test",
                          "password":"TestPassword@2026"
                        }
                        """))
                .andExpect(status().isOk());

        verify(passwordAuthenticationService).loginWithPassword(
                new CustomerPasswordAuthenticationService
                        .PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                EMAIL,
                                PASSWORD
                        )
        );
    }

    @Test
    void ambiguousLoginIdentifierIsRejected()
            throws Exception {

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"EMAIL",
                          "destination":"customer@example.test",
                          "phone":"9000000001",
                          "password":"TestPassword@2026"
                        }
                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(passwordAuthenticationService);
    }

    @Test
    void passwordIsNotTrimmedByController()
            throws Exception {

        when(passwordAuthenticationService.loginWithPassword(any()))
                .thenReturn(loginResult());

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "phone":"9000000001",
                          "password":" TestPassword@2026 "
                        }
                        """))
                .andExpect(status().isOk());

        verify(passwordAuthenticationService).loginWithPassword(
                new CustomerPasswordAuthenticationService
                        .PasswordLoginRequest(
                                CustomerOtpChannel.MOBILE,
                                "9000000001",
                                " TestPassword@2026 "
                        )
        );
    }

    @Test
    void otpLoginReturnsBearerToken()
            throws Exception {

        when(loginService.loginWithOtp(any()))
                .thenReturn(loginResult());

        mvc.perform(post("/api/auth/login-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"MOBILE",
                          "destination":"%s",
                          "challengeId":"%s",
                          "verificationToken":"%s"
                        }
                        """.formatted(
                                MOBILE,
                                CHALLENGE_ID,
                                TOKEN
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("test-jwt"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));

        verify(loginService).loginWithOtp(
                new CustomerLoginService.OtpLoginRequest(
                        CustomerOtpChannel.MOBILE,
                        MOBILE,
                        CHALLENGE_ID,
                        TOKEN
                )
        );
    }

    @Test
    void forgotPasswordUsesFixedPasswordResetPurpose()
            throws Exception {

        when(otpService.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                EMAIL
        )).thenReturn(otpResult());

        mvc.perform(post("/api/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"EMAIL",
                          "destination":"customer@example.test"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true));

        verify(otpService).requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                EMAIL
        );
    }

    @Test
    void mobileForgotPasswordUsesFixedResetPurpose()
            throws Exception {

        when(otpService.requestOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.PASSWORD_RESET,
                MOBILE
        )).thenReturn(otpResult());

        mvc.perform(post("/api/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"MOBILE",
                          "destination":"+919000000001"
                        }
                        """))
                .andExpect(status().isOk());

        verify(otpService).requestOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.PASSWORD_RESET,
                MOBILE
        );
    }

    @Test
    void passwordResetDoesNotIssueJwt()
            throws Exception {

        when(passwordResetService.resetPassword(any()))
                .thenReturn(
                        new CustomerPasswordResetService.PasswordResetResult(
                                true,
                                "Password reset successful. Please log in again."
                        )
                );

        mvc.perform(post("/api/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"EMAIL",
                          "destination":"%s",
                          "challengeId":"%s",
                          "verificationToken":"%s",
                          "newPassword":"%s",
                          "confirmPassword":"%s"
                        }
                        """.formatted(
                                EMAIL,
                                CHALLENGE_ID,
                                TOKEN,
                                PASSWORD,
                                PASSWORD
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.newPassword").doesNotExist())
                .andExpect(jsonPath("$.verificationToken").doesNotExist());

        verify(passwordResetService).resetPassword(
                new CustomerPasswordResetService.PasswordResetRequest(
                        CustomerOtpChannel.EMAIL,
                        EMAIL,
                        CHALLENGE_ID,
                        TOKEN,
                        PASSWORD,
                        PASSWORD
                )
        );
    }

    @Test
    void invalidCredentialsReturnGenericUnauthorizedResponse()
            throws Exception {

        when(passwordAuthenticationService.loginWithPassword(any()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Sensitive account lookup detail"
                ));

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "phone":"9000000001",
                          "password":"wrong-password"
                        }
                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("Invalid or expired credentials."));
    }

    @Test
    void malformedJsonReturnsSanitizedBadRequest()
            throws Exception {

        mvc.perform(post("/api/auth/login-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Invalid authentication request."));

        verifyNoInteractions(passwordAuthenticationService);
    }

    @Test
    void invalidEnumReturnsBadRequest()
            throws Exception {

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"INVALID",
                          "purpose":"EMAIL_REGISTRATION",
                          "destination":"customer@example.test"
                        }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(otpService);
    }

    @Test
    void missingRequestBodyReturnsBadRequest()
            throws Exception {

        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registrationService);
    }

    @Test
    void databaseFailureReturnsSanitizedServiceUnavailable()
            throws Exception {

        when(registrationService.register(any()))
                .thenThrow(new DataAccessResourceFailureException(
                        "Sensitive database connection details"
                ));

        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.message").value(
                        "Authentication service is temporarily unavailable."
                ));
    }

    @Test
    void illegalArgumentDoesNotExposeInternalDetails()
            throws Exception {

        when(registrationService.register(any()))
                .thenThrow(new IllegalArgumentException(
                        "Sensitive internal argument"
                ));

        mvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Invalid authentication request."));
    }

    @Test
    void missingAuthenticationDataReturnsGenericUnauthorized()
            throws Exception {

        when(loginService.loginWithOtp(any()))
                .thenThrow(new java.util.NoSuchElementException(
                        "Sensitive customer lookup details"
                ));

        mvc.perform(post("/api/auth/login-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message")
                        .value("Invalid or expired credentials."));
    }

    @Test
    void unavailableOtpProviderReturnsServiceUnavailable()
            throws Exception {

        when(otpService.requestOtp(any(), any(), anyString()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Sensitive provider configuration"
                ));

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "channel":"MOBILE",
                          "purpose":"MOBILE_LOGIN",
                          "destination":"+919000000001"
                        }
                        """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Authentication service is temporarily unavailable."
                ));
    }

    @Test
    void invalidResetTokenReturnsUnauthorized()
            throws Exception {

        when(passwordResetService.resetPassword(any()))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid verification token"
                ));

        mvc.perform(post("/api/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.token").doesNotExist());
    }
}
