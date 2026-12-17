package com.sangam.sangamdairybackend.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class CustomerPasswordSecurityService {

    private static final int MIN_PASSWORD_LENGTH = 12;

    private static final int MAX_PASSWORD_BYTES = 72;

    private static final Pattern SUPPORTED_BCRYPT_HASH =
            Pattern.compile(
                    "^\\$2[aby]\\$(10|11|12)\\$[./A-Za-z0-9]{53}$"
            );

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder(12);

    private final String dummyPasswordHash =
            passwordEncoder.encode(
                    UUID.randomUUID().toString()
            );

    public void validateNewPassword(String password) {

        if (password == null || password.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password is required.");
        }

        if (password.codePointCount(
                0, password.length()) < MIN_PASSWORD_LENGTH) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password must contain at least 12 characters.");
        }

        if (!StandardCharsets.UTF_8
                .newEncoder()
                .canEncode(password)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password contains invalid characters.");
        }

        if (password.getBytes(
                StandardCharsets.UTF_8).length
                > MAX_PASSWORD_BYTES) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password must not exceed 72 UTF-8 bytes.");
        }

        if (password.codePoints()
                .anyMatch(Character::isISOControl)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password contains unsupported control characters.");
        }
    }

    public String encodeNewPassword(String password) {

        validateNewPassword(password);

        return passwordEncoder.encode(password);
    }

    public boolean isValidLoginPassword(String password) {

        return password != null
                && !password.isEmpty()
                && password.length() <= MAX_PASSWORD_BYTES
                && StandardCharsets.UTF_8
                        .newEncoder()
                        .canEncode(password)
                && password.getBytes(
                        StandardCharsets.UTF_8).length
                        <= MAX_PASSWORD_BYTES
                && password.codePoints()
                        .noneMatch(Character::isISOControl);
    }

    public boolean isSupportedPasswordHash(
            String encodedPassword) {

        return encodedPassword != null
                && SUPPORTED_BCRYPT_HASH
                        .matcher(encodedPassword)
                        .matches();
    }

    public boolean matches(
            String rawPassword,
            String encodedPassword) {

        if (!isValidLoginPassword(rawPassword)) {

            return false;
        }

        if (!isSupportedPasswordHash(encodedPassword)) {

            performDummyVerification(rawPassword);

            return false;
        }

        try {

            return passwordEncoder.matches(
                    rawPassword,
                    encodedPassword
            );

        } catch (IllegalArgumentException ex) {

            performDummyVerification(rawPassword);

            return false;
        }
    }

    public void performDummyVerification(
            String rawPassword) {

        String candidate =
                isValidLoginPassword(rawPassword)
                        ? rawPassword
                        : "InvalidLoginPassword";

        passwordEncoder.matches(
                candidate,
                dummyPasswordHash
        );
    }
}
