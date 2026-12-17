package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerAuthOtpDeliveryService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    CustomerAuthOtpDeliveryService.class
            );

    private final JavaMailSender mailSender;

    private final CustomerSmsOtpDeliveryService smsDeliveryService;

    private final boolean mailEnabled;

    private final String fromEmail;

    public CustomerAuthOtpDeliveryService(
            JavaMailSender mailSender,
            CustomerSmsOtpDeliveryService smsDeliveryService,
            @Value("${app.mail.enabled:false}")
            boolean mailEnabled,
            @Value("${app.mail.from:}")
            String fromEmail) {

        this.mailSender = mailSender;
        this.smsDeliveryService = smsDeliveryService;
        this.mailEnabled = mailEnabled;
        this.fromEmail = fromEmail;
    }

    public void requireAvailable(
            CustomerOtpChannel channel) {

        if (channel == null) {

            throw new IllegalArgumentException(
                    "OTP channel is required."
            );
        }

        switch (channel) {

            case EMAIL -> requireEmailAvailable();

            case MOBILE ->
                    smsDeliveryService.requireAvailable();
        }
    }

    @Transactional(propagation = Propagation.NEVER)
    public void deliverOtp(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String otp) {

        validateChannelAndPurpose(
                channel,
                purpose
        );

        validateOtp(otp);

        String normalizedDestination =
                CustomerAuthOtpLockService
                        .normalizeDestination(
                                channel,
                                destination
                        );

        switch (channel) {

            case EMAIL -> sendEmailOtp(
                    normalizedDestination,
                    otp,
                    purpose
            );

            case MOBILE -> smsDeliveryService.sendOtp(
                    normalizedDestination,
                    otp,
                    purpose
            );
        }
    }

    private void requireEmailAvailable() {

        if (!mailEnabled
                || fromEmail == null
                || fromEmail.isBlank()) {

            throw emailUnavailable();
        }
    }

    private void sendEmailOtp(
            String destination,
            String otp,
            CustomerOtpPurpose purpose) {

        requireEmailAvailable();

        try {

            SimpleMailMessage message =
                    new SimpleMailMessage();

            message.setFrom(fromEmail);

            message.setTo(destination);

            message.setSubject(
                    subjectFor(purpose)
            );

            message.setText(
                    buildEmailBody(
                            otp,
                            purpose
                    )
            );

            mailSender.send(message);

        } catch (RuntimeException exception) {

            log.warn(
                    "Customer authentication email OTP delivery failed."
            );

            throw emailUnavailable();
        }
    }

    private String subjectFor(
            CustomerOtpPurpose purpose) {

        return switch (purpose) {

            case EMAIL_REGISTRATION ->
                    "Sangam Dairy - Email verification";

            case EMAIL_LOGIN ->
                    "Sangam Dairy - Login verification";

            case PASSWORD_RESET ->
                    "Sangam Dairy - Password reset";

            default -> throw new IllegalArgumentException(
                    "Unsupported email OTP purpose."
            );
        };
    }

    private String buildEmailBody(
            String otp,
            CustomerOtpPurpose purpose) {

        String action = switch (purpose) {

            case EMAIL_REGISTRATION ->
                    "verify your email address";

            case EMAIL_LOGIN ->
                    "complete your login";

            case PASSWORD_RESET ->
                    "reset your password";

            default -> throw new IllegalArgumentException(
                    "Unsupported email OTP purpose."
            );
        };

        return """
                Hello,

                Use the following verification code to %s:

                %s

                This code is valid for 5 minutes from issuance.

                Do not share this code with anyone.

                If you did not request this code, you can ignore this email.

                Regards,
                Sangam Dairy Team
                """.formatted(action, otp);
    }

    private void validateOtp(String otp) {

        if (otp == null || !otp.matches("[0-9]{6}")) {

            throw new IllegalArgumentException(
                    "Invalid OTP format."
            );
        }
    }

    private void validateChannelAndPurpose(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose) {

        if (channel == null || purpose == null) {

            throw new IllegalArgumentException(
                    "OTP channel and purpose are required."
            );
        }

        boolean supported = switch (channel) {

            case EMAIL ->
                    purpose == CustomerOtpPurpose.EMAIL_REGISTRATION
                    || purpose == CustomerOtpPurpose.EMAIL_LOGIN
                    || purpose == CustomerOtpPurpose.PASSWORD_RESET;

            case MOBILE ->
                    purpose == CustomerOtpPurpose.MOBILE_REGISTRATION
                    || purpose == CustomerOtpPurpose.MOBILE_LOGIN
                    || purpose == CustomerOtpPurpose.PASSWORD_RESET;
        };

        if (!supported) {

            throw new IllegalArgumentException(
                    "Unsupported OTP channel and purpose."
            );
        }
    }

    private ResponseStatusException emailUnavailable() {

        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Email delivery is currently unavailable."
        );
    }
}