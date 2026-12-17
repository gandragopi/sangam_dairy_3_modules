package com.sangam.sangamdairybackend.util;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Component
public class CustomerOtpSecurityUtil {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    private final SecretKeySpec secretKey;

    public CustomerOtpSecurityUtil(
            @Value("${app.customer.otp.secret}") String secret
    ) {

        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "Customer OTP secret is required"
            );
        }

        byte[] decodedKey;

        try {
            decodedKey = Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                    "Customer OTP secret must be valid Base64"
            );
        }

        if (decodedKey.length < 32) {
            throw new IllegalStateException(
                    "Customer OTP secret must contain at least 32 bytes"
            );
        }

        this.secretKey = new SecretKeySpec(
                decodedKey,
                HMAC_ALGORITHM
        );
    }

    public String generateOtp() {

        return String.format(
                Locale.ROOT,
                "%06d",
                secureRandom.nextInt(1_000_000)
        );
    }

    public String generateVerificationToken() {

        byte[] tokenBytes = new byte[TOKEN_BYTES];

        secureRandom.nextBytes(tokenBytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);
    }

    public String hashOtp(
            UUID challengeId,
            String email,
            String otp
    ) {

        if (otp == null || !otp.matches("[0-9]{6}")) {
            throw new IllegalArgumentException(
                    "Invalid OTP format"
            );
        }

        return hash(
                "customer-registration-otp",
                challengeId,
                email,
                otp
        );
    }

    public boolean matchesOtp(
            UUID challengeId,
            String email,
            String otp,
            String storedHash
    ) {

        if (otp == null
                || !otp.matches("[0-9]{6}")
                || !isValidHash(storedHash)) {

            return false;
        }

        return constantTimeEquals(
                hashOtp(challengeId, email, otp),
                storedHash
        );
    }

    public String hashVerificationToken(
            UUID challengeId,
            String email,
            String token
    ) {

        if (!isValidToken(token)) {
            throw new IllegalArgumentException(
                    "Invalid verification token format"
            );
        }

        return hash(
                "customer-registration-token",
                challengeId,
                email,
                token
        );
    }

    public boolean matchesVerificationToken(
            UUID challengeId,
            String email,
            String token,
            String storedHash
    ) {

        if (!isValidToken(token)
                || !isValidHash(storedHash)) {

            return false;
        }

        return constantTimeEquals(
                hashVerificationToken(
                        challengeId,
                        email,
                        token
                ),
                storedHash
        );
    }

    private String hash(
            String purpose,
            UUID challengeId,
            String email,
            String value
    ) {

        if (challengeId == null) {
            throw new IllegalArgumentException(
                    "Challenge ID is required"
            );
        }

        String normalizedEmail = normalizeEmail(email);

        String payload = purpose
                + "|" + challengeId
                + "|" + normalizedEmail
                + "|" + value;

        try {

            Mac mac = Mac.getInstance(HMAC_ALGORITHM);

            mac.init(secretKey);

            byte[] result = mac.doFinal(
                    payload.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(result);

        } catch (java.security.GeneralSecurityException ex) {

            throw new IllegalStateException(
                    "Unable to protect customer verification data",
                    ex
            );
        }
    }

    private String normalizeEmail(String email) {

        if (email == null
                || email.isBlank()
                || email.length() > 254
                || email.indexOf('|') >= 0
                || email.chars().anyMatch(Character::isISOControl)) {

            throw new IllegalArgumentException(
                    "Invalid email address"
            );
        }

        return email.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isValidToken(String token) {

        if (token == null
                || !token.matches("[A-Za-z0-9_-]{43}")) {

            return false;
        }

        try {

            byte[] decoded = Base64.getUrlDecoder().decode(token);

            return decoded.length == TOKEN_BYTES
                    && Base64.getUrlEncoder()
                            .withoutPadding()
                            .encodeToString(decoded)
                            .equals(token);

        } catch (IllegalArgumentException ex) {

            return false;
        }
    }

    private boolean isValidHash(String hash) {

        return hash != null
                && hash.matches("[0-9a-f]{64}");
    }

    private boolean constantTimeEquals(
            String calculatedHash,
            String storedHash
    ) {

        return MessageDigest.isEqual(
                HexFormat.of().parseHex(calculatedHash),
                HexFormat.of().parseHex(storedHash)
        );
    }


    public String hashChallengeOtp(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String customerId,
            String otp
    ) {

        if (otp == null || !otp.matches("[0-9]{6}")) {

            throw new IllegalArgumentException(
                    "Invalid OTP format"
            );
        }

        return hashChallengeValue(
                "customer-auth-otp-v1",
                challengeId,
                channel,
                purpose,
                destination,
                customerId,
                otp
        );
    }

    public boolean matchesChallengeOtp(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String customerId,
            String otp,
            String storedHash
    ) {

        if (otp == null
                || !otp.matches("[0-9]{6}")
                || !isValidHash(storedHash)) {

            return false;
        }

        try {

            return constantTimeEquals(
                    hashChallengeOtp(
                            challengeId,
                            channel,
                            purpose,
                            destination,
                            customerId,
                            otp
                    ),
                    storedHash
            );

        } catch (IllegalArgumentException ex) {

            return false;
        }
    }

    public String hashChallengeToken(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String customerId,
            String token
    ) {

        if (!isValidToken(token)) {

            throw new IllegalArgumentException(
                    "Invalid verification token format"
            );
        }

        return hashChallengeValue(
                "customer-auth-token-v1",
                challengeId,
                channel,
                purpose,
                destination,
                customerId,
                token
        );
    }

    public boolean matchesChallengeToken(
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String customerId,
            String token,
            String storedHash
    ) {

        if (!isValidToken(token)
                || !isValidHash(storedHash)) {

            return false;
        }

        try {

            return constantTimeEquals(
                    hashChallengeToken(
                            challengeId,
                            channel,
                            purpose,
                            destination,
                            customerId,
                            token
                    ),
                    storedHash
            );

        } catch (IllegalArgumentException ex) {

            return false;
        }
    }

    private String hashChallengeValue(
            String domain,
            UUID challengeId,
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            String customerId,
            String value
    ) {

        if (challengeId == null
                || channel == null
                || purpose == null) {

            throw new IllegalArgumentException(
                    "Invalid authentication challenge"
            );
        }

        validateChannelAndPurpose(channel, purpose);

        String normalizedDestination =
                normalizeChallengeDestination(
                        channel,
                        destination
                );

        String normalizedCustomerId =
                validateChallengeCustomerId(
                        purpose,
                        customerId
                );

        String payload = domain
                + "|" + challengeId
                + "|" + channel.name()
                + "|" + purpose.name()
                + "|" + normalizedDestination
                + "|" + normalizedCustomerId
                + "|" + value;

        try {

            Mac mac = Mac.getInstance(HMAC_ALGORITHM);

            mac.init(secretKey);

            return HexFormat.of().formatHex(
                    mac.doFinal(
                            payload.getBytes(
                                    StandardCharsets.UTF_8
                            )
                    )
            );

        } catch (java.security.GeneralSecurityException ex) {

            throw new IllegalStateException(
                    "Unable to protect customer authentication data",
                    ex
            );
        }
    }

    private void validateChannelAndPurpose(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose
    ) {

        boolean valid = switch (purpose) {

            case EMAIL_REGISTRATION, EMAIL_LOGIN ->
                    channel == CustomerOtpChannel.EMAIL;

            case MOBILE_REGISTRATION, MOBILE_LOGIN ->
                    channel == CustomerOtpChannel.MOBILE;

            case PASSWORD_RESET -> true;
        };

        if (!valid) {

            throw new IllegalArgumentException(
                    "Invalid OTP channel and purpose combination"
            );
        }
    }

    private String normalizeChallengeDestination(
            CustomerOtpChannel channel,
            String destination
    ) {

        if (channel == CustomerOtpChannel.EMAIL) {

            String email = normalizeEmail(destination);

            if (!email.matches(
                    "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
            )) {

                throw new IllegalArgumentException(
                        "Invalid email destination"
                );
            }

            return email;
        }

        try {

            return CustomerMobileNumberUtil.normalize(
                    destination
            );

        } catch (ResponseStatusException ex) {

            throw new IllegalArgumentException(
                    "Invalid mobile destination"
            );
        }
    }

    private String validateChallengeCustomerId(
            CustomerOtpPurpose purpose,
            String customerId
    ) {

        boolean registration =
                purpose == CustomerOtpPurpose.EMAIL_REGISTRATION
                || purpose == CustomerOtpPurpose.MOBILE_REGISTRATION;

        if (registration) {

            if (customerId != null) {

                throw new IllegalArgumentException(
                        "Registration challenge cannot contain a customer ID"
                );
            }

            return "";
        }

        if (customerId == null
                || customerId.isBlank()
                || customerId.length() > 255
                || !customerId.equals(customerId.trim())
                || customerId.indexOf('|') >= 0
                || customerId.chars()
                        .anyMatch(Character::isISOControl)) {

            throw new IllegalArgumentException(
                    "Valid customer ID is required"
            );
        }

        return customerId;
    }

}
