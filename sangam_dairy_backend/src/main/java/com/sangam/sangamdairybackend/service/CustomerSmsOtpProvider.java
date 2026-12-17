package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

/**
 * Provider-independent contract for customer SMS OTP delivery.
 *
 * Implementations must use secure provider communication,
 * bounded network timeouts and externally managed credentials.
 *
 * OTP values and destination numbers must never be logged.
 *
 * Successful completion means the SMS provider accepted
 * the delivery request. It does not guarantee handset receipt.
 *
 * Implementations must throw an exception when delivery
 * fails or provider acceptance cannot be confirmed.
 */
public interface CustomerSmsOtpProvider {

    void sendOtp(
            String normalizedMobileNumber,
            String otp,
            CustomerOtpPurpose purpose
    );
}