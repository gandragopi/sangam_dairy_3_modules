package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.service.CustomerAuthOtpService;
import com.sangam.sangamdairybackend.service.CustomerRegistrationService;
import com.sangam.sangamdairybackend.service.CustomerLoginService;
import com.sangam.sangamdairybackend.service.CustomerPasswordAuthenticationService;
import com.sangam.sangamdairybackend.service.CustomerPasswordResetService;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final CustomerAuthOtpService otpService;

    private final CustomerRegistrationService registrationService;

    private final CustomerLoginService loginService;

    private final CustomerPasswordAuthenticationService
            passwordAuthenticationService;

    private final CustomerPasswordResetService passwordResetService;

    public AuthController(
            CustomerAuthOtpService otpService,
            CustomerRegistrationService registrationService,
            CustomerLoginService loginService,
            CustomerPasswordAuthenticationService passwordAuthenticationService,
            CustomerPasswordResetService passwordResetService) {

        this.otpService = otpService;
        this.registrationService = registrationService;
        this.loginService = loginService;
        this.passwordAuthenticationService =
                passwordAuthenticationService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/send-otp")
    public ResponseEntity<OtpResponse> sendOtp(
            @RequestBody OtpRequest request) {

        requireRequest(request);

        var result = otpService.requestOtp(
                request.channel(),
                request.purpose(),
                request.destination()
        );

        return noStore(toOtpResponse(result));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<OtpVerificationResponse> verifyOtp(
            @RequestBody VerifyOtpRequest request) {

        requireRequest(request);

        var result = otpService.verifyOtp(
                request.challengeId(),
                request.channel(),
                request.purpose(),
                request.destination(),
                request.otp()
        );

        return noStore(
                new OtpVerificationResponse(
                        true,
                        result.verified(),
                        result.challengeId(),
                        result.verificationToken(),
                        result.verificationTokenExpiresAt(),
                        "OTP verified successfully."
                )
        );
    }

    @PostMapping("/register")
    public ResponseEntity<CustomerRegistrationService.RegistrationResult>
    register(
            @RequestBody CustomerRegistrationService.RegistrationRequest
                    request) {

        requireRequest(request);

        return noStore(
                registrationService.register(request)
        );
    }

    @PostMapping("/login-password")
    public ResponseEntity<CustomerLoginService.LoginResult>
    loginPassword(
            @RequestBody PasswordLoginRequest request) {

        requireRequest(request);

        CustomerOtpChannel channel = request.channel();

        String destination = request.destination();

        // Preserve the existing frontend phone field for
        // password login only. It may contain email or mobile.

        if (request.phone() != null) {

            if (channel != null || destination != null) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Provide only one login identifier format."
                );
            }

            destination = request.phone();

            channel = destination.contains("@")
                    ? CustomerOtpChannel.EMAIL
                    : CustomerOtpChannel.MOBILE;
        }

        return noStore(
                passwordAuthenticationService.loginWithPassword(
                        new CustomerPasswordAuthenticationService
                                .PasswordLoginRequest(
                                        channel,
                                        destination,
                                        request.password()
                                )
                )
        );
    }

    @PostMapping("/login-otp")
    public ResponseEntity<CustomerLoginService.LoginResult>
    loginOtp(
            @RequestBody CustomerLoginService.OtpLoginRequest request) {

        requireRequest(request);

        return noStore(
                loginService.loginWithOtp(request)
        );
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<OtpResponse> forgotPassword(
            @RequestBody ForgotPasswordRequest request) {

        requireRequest(request);

        var result = otpService.requestOtp(
                request.channel(),
                CustomerOtpPurpose.PASSWORD_RESET,
                request.destination()
        );

        return noStore(toOtpResponse(result));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<CustomerPasswordResetService.PasswordResetResult>
    resetPassword(
            @RequestBody CustomerPasswordResetService.PasswordResetRequest
                    request) {

        requireRequest(request);

        return noStore(
                passwordResetService.resetPassword(request)
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatusException(
            ResponseStatusException exception) {

        int status = exception.getStatusCode().value();

        String message = switch (status) {

            case 400 -> "Invalid authentication request.";

            case 401 -> "Invalid or expired credentials.";

            case 403 -> "Access denied.";

            case 409 -> "Request could not be completed.";

            case 429 -> "Too many requests. Please try again later.";

            case 503 -> "Authentication service is temporarily unavailable.";

            default -> "Authentication request failed.";
        };

        return ResponseEntity.status(exception.getStatusCode())
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "success", false,
                        "message", message
                ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidJson() {

        return ResponseEntity.badRequest()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "success", false,
                        "message", "Invalid authentication request."
                ));
    }

    @ExceptionHandler({
            DataAccessException.class,
            TransactionException.class
    })
    public ResponseEntity<Map<String, Object>> handleDatabaseFailure() {

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "success", false,
                        "message",
                        "Authentication service is temporarily unavailable."
                ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidArgument() {

        return ResponseEntity.badRequest()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "success", false,
                        "message", "Invalid authentication request."
                ));
    }

    @ExceptionHandler(java.util.NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> handleMissingAuthenticationData() {

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "success", false,
                        "message", "Invalid or expired credentials."
                ));
    }


    private static void requireRequest(Object request) {

        if (request == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Authentication request is required."
            );
        }
    }

    private static <T> ResponseEntity<T> noStore(T response) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    private static OtpResponse toOtpResponse(
            CustomerAuthOtpService.OtpRequestResult result) {

        return new OtpResponse(
                result.accepted(),
                result.accepted(),
                result.challengeId(),
                result.message(),
                result.expiresInSeconds(),
                result.resendAfterSeconds()
        );
    }

    public record OtpRequest(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination) {

        @Override
        public String toString() {
            return "OtpRequest[REDACTED]";
        }
    }

    public record VerifyOtpRequest(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String otp) {

        @Override
        public String toString() {
            return "VerifyOtpRequest[REDACTED]";
        }
    }

    public record PasswordLoginRequest(
            CustomerOtpChannel channel,
            String destination,
            String phone,
            String password) {

        @Override
        public String toString() {
            return "PasswordLoginRequest[REDACTED]";
        }
    }

    public record ForgotPasswordRequest(
            CustomerOtpChannel channel,
            String destination) {

        @Override
        public String toString() {
            return "ForgotPasswordRequest[REDACTED]";
        }
    }

    public record OtpResponse(
            boolean success,
            boolean accepted,
            UUID challengeId,
            String message,
            int expiresInSeconds,
            int resendAfterSeconds) {

        @Override
        public String toString() {
            return "OtpResponse[REDACTED]";
        }
    }

    public record OtpVerificationResponse(
            boolean success,
            boolean verified,
            UUID challengeId,
            String verificationToken,
            Instant verificationTokenExpiresAt,
            String message) {

        @Override
        public String toString() {
            return "OtpVerificationResponse[REDACTED]";
        }
    }
}
