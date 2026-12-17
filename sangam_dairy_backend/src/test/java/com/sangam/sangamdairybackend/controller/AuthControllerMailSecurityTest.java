package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.service.CustomerAuthOtpService;
import com.sangam.sangamdairybackend.service.CustomerRegistrationService;
import com.sangam.sangamdairybackend.service.CustomerLoginService;
import com.sangam.sangamdairybackend.service.CustomerPasswordAuthenticationService;
import com.sangam.sangamdairybackend.service.CustomerPasswordResetService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

class AuthControllerMailSecurityTest {

    private static final String CUSTOMER_EMAIL =
            "customer@example.invalid";

    private static final String GENERIC_MESSAGE =
            "If the request is eligible, a verification code will be sent.";

    private CustomerAuthOtpService otpService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {

        otpService = mock(CustomerAuthOtpService.class);

        mvc = MockMvcBuilders.standaloneSetup(
                new AuthController(
                        otpService,
                        mock(CustomerRegistrationService.class),
                        mock(CustomerLoginService.class),
                        mock(CustomerPasswordAuthenticationService.class),
                        mock(CustomerPasswordResetService.class)
                )
        ).build();
    }

    private String request(String email) {

        return """
                {
                  "channel":"EMAIL",
                  "purpose":"EMAIL_REGISTRATION",
                  "destination":"%s"
                }
                """.formatted(email);
    }

    private void mockUnavailable(String internalReason) {

        when(otpService.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                CUSTOMER_EMAIL
        )).thenThrow(
                new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        internalReason
                )
        );
    }

    @Test
    void disabledMailReturnsSanitizedServiceUnavailable()
            throws Exception {

        mockUnavailable("Internal mail configuration is disabled");

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request(CUSTOMER_EMAIL)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Authentication service is temporarily unavailable."
                ))
                .andExpect(content().string(not(containsString(
                        "Internal mail configuration"
                ))));
    }

    @Test
    void missingSenderDoesNotExposeConfigurationDetails()
            throws Exception {

        mockUnavailable("MAIL_FROM is missing");

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request(CUSTOMER_EMAIL)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(content().string(not(containsString(
                        "MAIL_FROM"
                ))));
    }

    @Test
    void invalidEmailReturnsSanitizedBadRequest()
            throws Exception {

        when(otpService.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                "invalid-email"
        )).thenThrow(
                new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid email destination"
                )
        );

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request("invalid-email")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Invalid authentication request."
                ));
    }

    @Test
    void successfulEmailRequestDoesNotExposeOtpOrMailDetails()
            throws Exception {

        UUID challengeId = UUID.randomUUID();

        when(otpService.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                CUSTOMER_EMAIL
        )).thenReturn(
                new CustomerAuthOtpService.OtpRequestResult(
                        true,
                        challengeId,
                        GENERIC_MESSAGE,
                        300,
                        60
                )
        );

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request(CUSTOMER_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.challengeId")
                        .value(challengeId.toString()))
                .andExpect(jsonPath("$.otp").doesNotExist())
                .andExpect(jsonPath("$.otpHash").doesNotExist())
                .andExpect(jsonPath("$.sender").doesNotExist())
                .andExpect(jsonPath("$.smtpPassword").doesNotExist())
                .andExpect(jsonPath("$.verificationToken").doesNotExist());

        verify(otpService).requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                CUSTOMER_EMAIL
        );
    }

    @Test
    void deliveryFailureDecoyResponseDoesNotRevealFailure()
            throws Exception {

        UUID decoyChallengeId = UUID.randomUUID();

        when(otpService.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                CUSTOMER_EMAIL
        )).thenReturn(
                new CustomerAuthOtpService.OtpRequestResult(
                        true,
                        decoyChallengeId,
                        GENERIC_MESSAGE,
                        300,
                        60
                )
        );

        mvc.perform(post("/api/auth/send-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request(CUSTOMER_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.message")
                        .value(GENERIC_MESSAGE))
                .andExpect(jsonPath("$.challengeId")
                        .value(decoyChallengeId.toString()))
                .andExpect(jsonPath("$.deliveryStatus").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.otp").doesNotExist());
    }
}
