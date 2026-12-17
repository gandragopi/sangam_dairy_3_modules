package com.sangam.sangamdairybackend.util;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;


import static com.sangam.sangamdairybackend.enums.CustomerOtpPurpose.*;
import static org.junit.jupiter.api.Assertions.*;

class CustomerUnifiedOtpSecurityTest {

    private CustomerOtpSecurityUtil util;

    private UUID challengeId;



    private static final String EMAIL = "customer@example.com";

    private static final String CUSTOMER_ID = "CUST-12345678";

    private static final String OTP = "123456";

    @BeforeEach
    void setUp() {

        byte[] key = new byte[32];

        Arrays.fill(key, (byte) 7);

        util = new CustomerOtpSecurityUtil(
                Base64.getEncoder().encodeToString(key)
        );

        challengeId = UUID.randomUUID();
    }

    private String mobileLoginHash() {

        return util.hashChallengeOtp(
                challengeId,
                CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN,
                MOBILE_NUMBER(),
                CUSTOMER_ID,
                OTP
        );
    }

    private String MOBILE_NUMBER() {

        return "+919876543210";
    }

    @Test
    void acceptsMobileRegistrationOtp() {

        String hash = util.hashChallengeOtp(
                challengeId,
                CustomerOtpChannel.MOBILE,
                MOBILE_REGISTRATION,
                MOBILE_NUMBER(),
                null,
                OTP
        );

        assertTrue(util.matchesChallengeOtp(
                challengeId,
                CustomerOtpChannel.MOBILE,
                MOBILE_REGISTRATION,
                MOBILE_NUMBER(),
                null,
                OTP,
                hash
        ));
    }

    @Test
    void acceptsEmailRegistrationOtp() {

        String hash = util.hashChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                EMAIL_REGISTRATION, EMAIL, null, OTP
        );

        assertTrue(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                EMAIL_REGISTRATION, EMAIL, null, OTP, hash
        ));
    }

    @Test
    void acceptsMobileLoginOtp() {

        assertTrue(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, mobileLoginHash()
        ));
    }

    @Test
    void acceptsEmailLoginOtp() {

        String hash = util.hashChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                EMAIL_LOGIN, EMAIL, CUSTOMER_ID, OTP
        );

        assertTrue(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                EMAIL_LOGIN, EMAIL, CUSTOMER_ID, OTP, hash
        ));
    }

    @Test
    void acceptsMobilePasswordResetOtp() {

        String hash = util.hashChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP
        );

        assertTrue(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, hash
        ));
    }

    @Test
    void acceptsEmailPasswordResetOtp() {

        String hash = util.hashChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                PASSWORD_RESET, EMAIL, CUSTOMER_ID, OTP
        );

        assertTrue(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                PASSWORD_RESET, EMAIL, CUSTOMER_ID, OTP, hash
        ));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "9876543210",
            "919876543210",
            "+919876543210"
    })
    void normalizesMobileBeforeHashing(String number) {

        assertEquals(
                mobileLoginHash(),
                util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.MOBILE,
                        MOBILE_LOGIN, number, CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void normalizesEmailBeforeHashing() {

        assertEquals(
                util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.EMAIL,
                        EMAIL_LOGIN, EMAIL, CUSTOMER_ID, OTP
                ),
                util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.EMAIL,
                        EMAIL_LOGIN, " CUSTOMER@EXAMPLE.COM ",
                        CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void rejectsIncorrectOtp() {

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, "654321", mobileLoginHash()
        ));
    }

    @Test
    void rejectsDifferentChallenge() {

        assertFalse(util.matchesChallengeOtp(
                UUID.randomUUID(), CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, mobileLoginHash()
        ));
    }

    @Test
    void rejectsDifferentCustomer() {

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                "CUST-87654321", OTP, mobileLoginHash()
        ));
    }

    @Test
    void rejectsDifferentMobileNumber() {

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, "+919123456789",
                CUSTOMER_ID, OTP, mobileLoginHash()
        ));
    }

    @Test
    void rejectsLoginOtpForPasswordReset() {

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, mobileLoginHash()
        ));
    }

    @Test
    void rejectsRegistrationOtpForLogin() {

        String hash = util.hashChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_REGISTRATION, MOBILE_NUMBER(), null, OTP
        );

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, hash
        ));
    }

    @Test
    void rejectsCrossChannelPasswordResetOtp() {

        String hash = util.hashChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                PASSWORD_RESET, EMAIL, CUSTOMER_ID, OTP
        );

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, hash
        ));
    }

    @Test
    void rejectsInvalidChannelAndPurpose() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.EMAIL,
                        MOBILE_LOGIN, EMAIL, CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void rejectsMissingCustomerIdForLogin() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.MOBILE,
                        MOBILE_LOGIN, MOBILE_NUMBER(), null, OTP
                )
        );
    }

    @Test
    void rejectsMissingCustomerIdForPasswordReset() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.EMAIL,
                        PASSWORD_RESET, EMAIL, null, OTP
                )
        );
    }

    @Test
    void rejectsCustomerIdForRegistration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.MOBILE,
                        MOBILE_REGISTRATION, MOBILE_NUMBER(),
                        CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void rejectsInvalidMobileDestination() {

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, "12345",
                CUSTOMER_ID, OTP, mobileLoginHash()
        ));
    }

    @Test
    void rejectsInvalidEmailDestination() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.EMAIL,
                        EMAIL_LOGIN, "invalid-email",
                        CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void rejectsCustomerIdContainingDelimiter() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.MOBILE,
                        MOBILE_LOGIN, MOBILE_NUMBER(),
                        "CUST|12345678", OTP
                )
        );
    }

    @Test
    void rejectsMissingChallengeId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        null, CustomerOtpChannel.MOBILE,
                        MOBILE_LOGIN, MOBILE_NUMBER(),
                        CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void rejectsMissingChannel() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, null,
                        MOBILE_LOGIN, MOBILE_NUMBER(),
                        CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void rejectsMissingPurpose() {

        assertThrows(
                IllegalArgumentException.class,
                () -> util.hashChallengeOtp(
                        challengeId, CustomerOtpChannel.MOBILE,
                        null, MOBILE_NUMBER(), CUSTOMER_ID, OTP
                )
        );
    }

    @Test
    void acceptsMobileRegistrationToken() {

        String token = util.generateVerificationToken();

        String hash = util.hashChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_REGISTRATION, MOBILE_NUMBER(), null, token
        );

        assertTrue(util.matchesChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_REGISTRATION, MOBILE_NUMBER(),
                null, token, hash
        ));
    }

    @Test
    void acceptsEmailPasswordResetToken() {

        String token = util.generateVerificationToken();

        String hash = util.hashChallengeToken(
                challengeId, CustomerOtpChannel.EMAIL,
                PASSWORD_RESET, EMAIL, CUSTOMER_ID, token
        );

        assertTrue(util.matchesChallengeToken(
                challengeId, CustomerOtpChannel.EMAIL,
                PASSWORD_RESET, EMAIL, CUSTOMER_ID, token, hash
        ));
    }

    @Test
    void rejectsTokenForDifferentPurpose() {

        String token = util.generateVerificationToken();

        String hash = util.hashChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(), CUSTOMER_ID, token
        );

        assertFalse(util.matchesChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(),
                CUSTOMER_ID, token, hash
        ));
    }

    @Test
    void rejectsTokenForDifferentCustomer() {

        String token = util.generateVerificationToken();

        String hash = util.hashChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(), CUSTOMER_ID, token
        );

        assertFalse(util.matchesChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(),
                "CUST-87654321", token, hash
        ));
    }

    @Test
    void rejectsOtpHashAsTokenHash() {

        assertFalse(util.matchesChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID,
                util.generateVerificationToken(),
                mobileLoginHash()
        ));
    }

    @Test
    void rejectsTokenHashAsOtpHash() {

        String hash = util.hashChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, util.generateVerificationToken()
        );

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, hash
        ));
    }

    @Test
    void rejectsLegacyEmailOtpHashInUnifiedFlow() {

        String legacyHash = util.hashOtp(
                challengeId, EMAIL, OTP
        );

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.EMAIL,
                EMAIL_REGISTRATION, EMAIL,
                null, OTP, legacyHash
        ));
    }

    @Test
    void rejectsMalformedOtpAndHash() {

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, "123", mobileLoginHash()
        ));

        assertFalse(util.matchesChallengeOtp(
                challengeId, CustomerOtpChannel.MOBILE,
                MOBILE_LOGIN, MOBILE_NUMBER(),
                CUSTOMER_ID, OTP, "invalid-hash"
        ));
    }

    @Test
    void rejectsMalformedVerificationToken() {

        assertFalse(util.matchesChallengeToken(
                challengeId, CustomerOtpChannel.MOBILE,
                PASSWORD_RESET, MOBILE_NUMBER(),
                CUSTOMER_ID, "invalid-token", mobileLoginHash()
        ));
    }
}