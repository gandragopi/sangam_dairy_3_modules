package com.sangam.sangamdairybackend.service;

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
public class CustomerOtpDeliveryService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    CustomerOtpDeliveryService.class);

    private static final String DELIVERY_ERROR =
            "Unable to send verification email. Please try again later.";

    private final CustomerOtpTransactionService transactionService;

    private final JavaMailSender mailSender;

    private final boolean mailEnabled;

    private final String fromEmail;

    public CustomerOtpDeliveryService(
            CustomerOtpTransactionService transactionService,
            JavaMailSender mailSender,
            @Value("${app.mail.enabled:false}")
            boolean mailEnabled,
            @Value("${app.mail.from:}")
            String fromEmail) {

        this.transactionService = transactionService;
        this.mailSender = mailSender;
        this.mailEnabled = mailEnabled;
        this.fromEmail = fromEmail;
    }

    @Transactional(propagation = Propagation.NEVER)
    public void sendOtp(String requestedEmail) {

        String email =
                CustomerOtpTransactionService
                        .normalizeEmail(requestedEmail);

        if (!mailEnabled
                || fromEmail == null
                || fromEmail.isBlank()) {

            throw deliveryUnavailable();
        }

        var prepared =
                transactionService.prepareOtp(email);

        try {

            SimpleMailMessage message =
                    new SimpleMailMessage();

            message.setFrom(fromEmail);
            message.setTo(prepared.email());

            message.setSubject(
                    "Sangam Dairy - Email Verification OTP");

            message.setText(
                    "Hello,\n\n"
                    + "Your Sangam Dairy verification OTP is: "
                    + prepared.otp()
                    + "\n\n"
                    + "This code expires in 5 minutes.\n"
                    + "Do not share this code with anyone.\n\n"
                    + "If you did not request this code, "
                    + "ignore this email.");

            mailSender.send(message);

        } catch (RuntimeException ex) {

            log.warn("Customer OTP email delivery failed.");

            try {

                transactionService.invalidateDeliveryFailure(
                        prepared.email(),
                        prepared.challengeId());

            } catch (RuntimeException invalidationFailure) {

                log.error(
                        "Unable to invalidate failed OTP delivery.");
            }

            throw deliveryUnavailable();
        }
    }

    private static ResponseStatusException
            deliveryUnavailable() {

        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                DELIVERY_ERROR);
    }
}