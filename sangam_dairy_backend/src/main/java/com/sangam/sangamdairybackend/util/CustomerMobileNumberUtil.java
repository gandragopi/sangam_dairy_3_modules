package com.sangam.sangamdairybackend.util;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class CustomerMobileNumberUtil {

    private CustomerMobileNumberUtil() {
    }

    public static String normalize(String mobileNumber) {

        if (mobileNumber == null
                || mobileNumber.isBlank()
                || mobileNumber.length() > 20
                || mobileNumber.chars()
                        .anyMatch(Character::isISOControl)) {

            throw invalidMobileNumber();
        }

        String normalized = mobileNumber.trim();

        if (normalized.matches("[6-9][0-9]{9}")) {

            return "+91" + normalized;
        }

        if (normalized.matches("91[6-9][0-9]{9}")) {

            return "+" + normalized;
        }

        if (normalized.matches("\\+91[6-9][0-9]{9}")) {

            return normalized;
        }

        throw invalidMobileNumber();
    }

    public static String toLocalNumber(String mobileNumber) {

        return normalize(mobileNumber).substring(3);
    }

    private static ResponseStatusException invalidMobileNumber() {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Enter a valid Indian mobile number."
        );
    }
}