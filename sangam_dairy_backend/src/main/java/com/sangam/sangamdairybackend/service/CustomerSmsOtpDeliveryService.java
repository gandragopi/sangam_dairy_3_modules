package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.util.CustomerMobileNumberUtil;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerSmsOtpDeliveryService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    CustomerSmsOtpDeliveryService.class
            );

    private final ObjectProvider<CustomerSmsOtpProvider>
            provider;

    private final boolean smsEnabled;

    public CustomerSmsOtpDeliveryService(
            ObjectProvider<CustomerSmsOtpProvider> provider,
            @Value("${app.sms.enabled:false}")
            boolean smsEnabled) {

        this.provider = provider;
        this.smsEnabled = smsEnabled;
    }

    public void requireAvailable() {

        requireProvider();
    }

    private CustomerSmsOtpProvider requireProvider() {

        if (!smsEnabled) {

            throw unavailable();
        }

        CustomerSmsOtpProvider configuredProvider;

        try {

            configuredProvider = provider.getIfUnique();

        } catch (RuntimeException exception) {

            log.warn("SMS provider initialization failed.");

            throw unavailable();
        }

        if (configuredProvider == null) {

            throw unavailable();
        }

        return configuredProvider;
    }

    @Transactional(propagation = Propagation.NEVER)
    public void sendOtp(
            String mobileNumber,
            String otp,
            CustomerOtpPurpose purpose) {

        String normalizedMobile =
                CustomerMobileNumberUtil.normalize(
                        mobileNumber
                );

        validateOtp(otp);
        validatePurpose(purpose);

        CustomerSmsOtpProvider configuredProvider =
                requireProvider();

        try {

            configuredProvider.sendOtp(
                    normalizedMobile,
                    otp,
                    purpose
            );

        } catch (RuntimeException exception) {

            log.warn("Customer SMS OTP delivery failed.");

            throw unavailable();
        }
    }

    private void validateOtp(String otp) {

        if (otp == null || !otp.matches("[0-9]{6}")) {

            throw new IllegalArgumentException(
                    "Invalid OTP format."
            );
        }
    }

    private void validatePurpose(
            CustomerOtpPurpose purpose) {

        if (purpose != CustomerOtpPurpose.MOBILE_REGISTRATION
                && purpose != CustomerOtpPurpose.MOBILE_LOGIN
                && purpose != CustomerOtpPurpose.PASSWORD_RESET) {

            throw new IllegalArgumentException(
                    "Unsupported SMS OTP purpose."
            );
        }
    }

    private ResponseStatusException unavailable() {

        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "SMS delivery is currently unavailable."
        );
    }
}