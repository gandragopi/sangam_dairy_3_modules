package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class CustomerLoginService {

    private final CustomerAuthOtpTransactionService otpService;

    private final CustomerAccountSecurityService accountSecurityService;

    private final CustomerJwtService jwtService;

    public CustomerLoginService(
            CustomerAuthOtpTransactionService otpService,
            CustomerAccountSecurityService accountSecurityService,
            CustomerJwtService jwtService) {

        this.otpService = otpService;
        this.accountSecurityService = accountSecurityService;
        this.jwtService = jwtService;
    }

    @Transactional
    public LoginResult loginWithOtp(
            OtpLoginRequest request) {

        if (request == null
                || request.channel() == null
                || request.destination() == null
                || request.destination().isBlank()
                || request.challengeId() == null
                || request.verificationToken() == null
                || !request.verificationToken()
                        .matches("[A-Za-z0-9_-]{43}")) {

            throw invalidCredentials();
        }

        CustomerOtpPurpose purpose =
                switch (request.channel()) {

                    case MOBILE ->
                            CustomerOtpPurpose.MOBILE_LOGIN;

                    case EMAIL ->
                            CustomerOtpPurpose.EMAIL_LOGIN;
                };

        CustomerAuthOtpTransactionService.ConsumedVerification
                verification =
                otpService.consumeVerificationToken(
                        request.challengeId(),
                        request.channel(),
                        purpose,
                        request.destination(),
                        request.verificationToken()
                );

        if (verification.customerId() == null
                || verification.customerId().isBlank()) {

            throw invalidCredentials();
        }

        Customer customer =
                accountSecurityService.lockAccount(
                        verification.customerId()
                );

        if (!Boolean.TRUE.equals(customer.getActive())) {

            throw invalidCredentials();
        }

        boolean verifiedMobile =
                customer.isMobileVerified()
                && customer.getMobileVerifiedAt() != null
                && customer.getPhone() != null
                && !customer.getPhone().isBlank();

        boolean verifiedEmail =
                customer.isEmailVerified()
                && customer.getEmailVerifiedAt() != null
                && customer.getEmail() != null
                && !customer.getEmail().isBlank();

        if (request.channel() == CustomerOtpChannel.MOBILE
                && !verifiedMobile) {

            throw invalidCredentials();
        }

        if (request.channel() == CustomerOtpChannel.EMAIL
                && !verifiedEmail) {

            throw invalidCredentials();
        }

        String token = jwtService.generateToken(customer);

        return new LoginResult(
                true,
                customer.getId(),
                customer.getName(),
                verifiedEmail ? customer.getEmail() : null,
                verifiedMobile ? customer.getPhone() : null,
                token,
                "Bearer",
                jwtService.getTokenValiditySeconds(),
                "Login successful."
        );
    }

    private static ResponseStatusException
    invalidCredentials() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid or expired login credentials."
        );
    }

    public record OtpLoginRequest(
            CustomerOtpChannel channel,
            String destination,
            UUID challengeId,
            String verificationToken) {

        @Override
        public String toString() {

            return "OtpLoginRequest[REDACTED]";
        }
    }

    public record LoginResult(
            boolean success,
            String customerId,
            String name,
            String email,
            String phone,
            String token,
            String tokenType,
            long expiresIn,
            String message) {

        @Override
        public String toString() {

            return "LoginResult[REDACTED]";
        }
    }
}
