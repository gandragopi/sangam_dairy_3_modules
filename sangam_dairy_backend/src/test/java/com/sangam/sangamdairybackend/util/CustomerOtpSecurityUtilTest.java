package com.sangam.sangamdairybackend.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomerOtpSecurityUtilTest {

    private CustomerOtpSecurityUtil util;

    private UUID challengeId;

    private static final String EMAIL =
            "customer@example.com";

    private static final String OTP = "123456";

    private String testSecret(int length, byte value) {

        byte[] bytes = new byte[length];

        Arrays.fill(bytes, value);

        return Base64.getEncoder().encodeToString(bytes);
    }

    @BeforeEach
    void setUp() {

        util = new CustomerOtpSecurityUtil(
                testSecret(32, (byte) 7)
        );

        challengeId = UUID.randomUUID();
    }

    @Test
    void rejectsNullSecret() {

        assertThrows(
                IllegalStateException.class,
                () -> new CustomerOtpSecurityUtil(null)
        );
    }

    @Test
    void rejectsBlankSecret() {

        assertThrows(
                IllegalStateException.class,
                () -> new CustomerOtpSecurityUtil(" ")
        );
    }

    @Test
    void rejectsInvalidBase64Secret() {

        assertThrows(
                IllegalStateException.class,
                () -> new CustomerOtpSecurityUtil("invalid!!!")
        );
    }

    @Test
    void rejectsShortSecret() {

        assertThrows(
                IllegalStateException.class,
                () -> new CustomerOtpSecurityUtil(
                        testSecret(31, (byte) 7)
                )
        );
    }

    @Test
    void accepts32ByteSecret() {

        assertDoesNotThrow(
                () -> new CustomerOtpSecurityUtil(
                        testSecret(32, (byte) 7)
                )
        );
    }

    @Test
    void acceptsLongerSecret() {

        assertDoesNotThrow(
                () -> new CustomerOtpSecurityUtil(
                        testSecret(64, (byte) 7)
                )
        );
    }

    @Test
    void generatesSixDigitOtp() {

        for (int i = 0; i < 100; i++) {

            assertTrue(
                    util.generateOtp().matches("[0-9]{6}")
            );
        }
    }

    @Test
    void generates256BitVerificationToken() {

        String token = util.generateVerificationToken();

        assertEquals(43, token.length());

        assertTrue(token.matches("[A-Za-z0-9_-]{43}"));

        assertEquals(
                32,
                Base64.getUrlDecoder().decode(token).length
        );
    }

    @Test
    void generatesDifferentVerificationTokens() {

        assertNotEquals(
                util.generateVerificationToken(),
                util.generateVerificationToken()
        );
    }

    @Test
    void produces64CharacterOtpHash() {

        String hash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        assertTrue(hash.matches("[0-9a-f]{64}"));
    }

    @Test
    void otpHashIsDeterministic() {

        assertEquals(
                util.hashOtp(challengeId, EMAIL, OTP),
                util.hashOtp(challengeId, EMAIL, OTP)
        );
    }

    @Test
    void acceptsCorrectOtp() {

        String hash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        assertTrue(
                util.matchesOtp(
                        challengeId, EMAIL, OTP, hash
                )
        );
    }

    @Test
    void rejectsIncorrectOtp() {

        String hash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        assertFalse(
                util.matchesOtp(
                        challengeId, EMAIL, "654321", hash
                )
        );
    }

    @Test
    void rejectsOtpForDifferentChallenge() {

        String hash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        assertFalse(
                util.matchesOtp(
                        UUID.randomUUID(), EMAIL, OTP, hash
                )
        );
    }

    @Test
    void rejectsOtpForDifferentEmail() {

        String hash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        assertFalse(
                util.matchesOtp(
                        challengeId,
                        "other@example.com",
                        OTP,
                        hash
                )
        );
    }

    @Test
    void normalizesEmailBeforeHashing() {

        assertEquals(
                util.hashOtp(challengeId, EMAIL, OTP),
                util.hashOtp(
                        challengeId,
                        " CUSTOMER@EXAMPLE.COM ",
                        OTP
                )
        );
    }

    @Test
    void differentSecretsProduceDifferentHashes() {

        CustomerOtpSecurityUtil other =
                new CustomerOtpSecurityUtil(
                        testSecret(32, (byte) 8)
                );

        assertNotEquals(
                util.hashOtp(challengeId, EMAIL, OTP),
                other.hashOtp(challengeId, EMAIL, OTP)
        );
    }

    @Test
    void rejectsInvalidOtpFormats() {

        String hash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        for (String invalid :
                new String[]{null, "", "12345", "1234567", "abcdef"}) {

            assertFalse(
                    util.matchesOtp(
                            challengeId, EMAIL, invalid, hash
                    )
            );
        }
    }

    @Test
    void rejectsInvalidStoredOtpHashes() {

        for (String invalid :
                new String[]{null, "", "invalid", "g".repeat(64)}) {

            assertFalse(
                    util.matchesOtp(
                            challengeId, EMAIL, OTP, invalid
                    )
            );
        }
    }

    @Test
    void refusesToHashInvalidOtp() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashOtp(
                        challengeId, EMAIL, "123"
                )
        );
    }

    @Test
    void rejectsMissingChallengeId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashOtp(null, EMAIL, OTP)
        );
    }

    @Test
    void rejectsInvalidEmailInput() {

        for (String invalid : new String[]{
                null,
                "",
                " ",
                "a".repeat(255),
                "customer|example.com",
                "customer\n@example.com"
        }) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> util.hashOtp(
                            challengeId, invalid, OTP
                    )
            );
        }
    }

    @Test
    void produces64CharacterVerificationTokenHash() {

        String token = util.generateVerificationToken();

        String hash = util.hashVerificationToken(
                challengeId, EMAIL, token
        );

        assertTrue(hash.matches("[0-9a-f]{64}"));

        assertNotEquals(token, hash);
    }

    @Test
    void acceptsCorrectVerificationToken() {

        String token = util.generateVerificationToken();

        String hash = util.hashVerificationToken(
                challengeId, EMAIL, token
        );

        assertTrue(
                util.matchesVerificationToken(
                        challengeId, EMAIL, token, hash
                )
        );
    }

    @Test
    void rejectsDifferentVerificationToken() {

        String token = util.generateVerificationToken();

        String hash = util.hashVerificationToken(
                challengeId, EMAIL, token
        );

        assertFalse(
                util.matchesVerificationToken(
                        challengeId,
                        EMAIL,
                        util.generateVerificationToken(),
                        hash
                )
        );
    }

    @Test
    void rejectsTokenForDifferentChallenge() {

        String token = util.generateVerificationToken();

        String hash = util.hashVerificationToken(
                challengeId, EMAIL, token
        );

        assertFalse(
                util.matchesVerificationToken(
                        UUID.randomUUID(), EMAIL, token, hash
                )
        );
    }

    @Test
    void rejectsTokenForDifferentEmail() {

        String token = util.generateVerificationToken();

        String hash = util.hashVerificationToken(
                challengeId, EMAIL, token
        );

        assertFalse(
                util.matchesVerificationToken(
                        challengeId,
                        "other@example.com",
                        token,
                        hash
                )
        );
    }

    @Test
    void rejectsInvalidVerificationTokenFormats() {

        String token = util.generateVerificationToken();

        String hash = util.hashVerificationToken(
                challengeId, EMAIL, token
        );

        for (String invalid : new String[]{
                null,
                "",
                "123456",
                "a".repeat(42),
                "a".repeat(44),
                "!".repeat(43),
                "A".repeat(42) + "B"
        }) {

            assertFalse(
                    util.matchesVerificationToken(
                            challengeId, EMAIL, invalid, hash
                    )
            );
        }
    }

    @Test
    void rejectsInvalidStoredVerificationTokenHashes() {

        String token = util.generateVerificationToken();

        for (String invalid :
                new String[]{null, "", "invalid", "g".repeat(64)}) {

            assertFalse(
                    util.matchesVerificationToken(
                            challengeId, EMAIL, token, invalid
                    )
            );
        }
    }

    @Test
    void refusesToHashInvalidVerificationToken() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashVerificationToken(
                        challengeId, EMAIL, "invalid"
                )
        );
    }

    @Test
    void rejectsOtpHashAsVerificationTokenHash() {

        String otpHash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        assertFalse(
                util.matchesVerificationToken(
                        challengeId,
                        EMAIL,
                        util.generateVerificationToken(),
                        otpHash
                )
        );
    }

    @Test
    void rejectsVerificationTokenHashAsOtpHash() {

        String tokenHash = util.hashVerificationToken(
                challengeId,
                EMAIL,
                util.generateVerificationToken()
        );

        assertFalse(
                util.matchesOtp(
                        challengeId, EMAIL, OTP, tokenHash
                )
        );
    }
}
