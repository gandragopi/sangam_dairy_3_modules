package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.CustomerAuthOtpChallenge;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.enums.CustomerOtpDeliveryStatus;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
@Transactional
class CustomerAuthOtpChallengeIntegrationTest {

    @Autowired
    private CustomerAuthOtpChallengeRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private CustomerAuthOtpChallenge newChallenge(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination) {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        CustomerAuthOtpChallenge challenge =
                new CustomerAuthOtpChallenge();

        challenge.setChallengeId(UUID.randomUUID());
        challenge.setChannel(channel);
        challenge.setPurpose(purpose);
        challenge.setDestination(destination);
        challenge.setOtpHash("a".repeat(64));

        challenge.setDeliveryStatus(
                CustomerOtpDeliveryStatus.PENDING
        );

        challenge.setFailedAttempts(0);
        challenge.setMaxAttempts(5);
        challenge.setCreatedAt(now);
        challenge.setExpiresAt(now.plusSeconds(300));
        challenge.setResendAvailableAt(now.plusSeconds(60));

        return challenge;
    }

    private CustomerAuthOtpChallenge createEmailChallenge() {

        return repository.saveAndFlush(
                newChallenge(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        "otp-test@example.test"
                )
        );
    }

    @Test
    void emailRegistrationChallengeCanBePersisted() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        entityManager.clear();

        CustomerAuthOtpChallenge stored = repository
                .findById(challenge.getChallengeId())
                .orElseThrow();

        assertEquals(
                CustomerOtpChannel.EMAIL,
                stored.getChannel()
        );

        assertEquals(
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                stored.getPurpose()
        );

        assertEquals(
                CustomerOtpDeliveryStatus.PENDING,
                stored.getDeliveryStatus()
        );

        assertEquals(0, stored.getFailedAttempts());
        assertEquals(5, stored.getMaxAttempts());
        assertNull(stored.getCustomerId());
    }

    @Test
    void mobileRegistrationChallengeCanBePersisted() {

        CustomerAuthOtpChallenge challenge =
                repository.saveAndFlush(
                        newChallenge(
                                CustomerOtpChannel.MOBILE,
                                CustomerOtpPurpose.MOBILE_REGISTRATION,
                                "+919000000021"
                        )
                );

        entityManager.clear();

        CustomerAuthOtpChallenge stored = repository
                .findById(challenge.getChallengeId())
                .orElseThrow();

        assertEquals(
                CustomerOtpChannel.MOBILE,
                stored.getChannel()
        );

        assertEquals(
                "+919000000021",
                stored.getDestination()
        );
    }

    @Test
    void challengeCanBeLockedByExactIdentity() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        entityManager.clear();

        CustomerAuthOtpChallenge locked = repository
                .findChallengeForUpdate(
                        challenge.getChallengeId(),
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        "otp-test@example.test"
                )
                .orElseThrow();

        assertEquals(
                challenge.getChallengeId(),
                locked.getChallengeId()
        );
    }

    @Test
    void incorrectPurposeCannotRetrieveChallenge() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        assertTrue(
                repository.findChallengeForUpdate(
                        challenge.getChallengeId(),
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.PASSWORD_RESET,
                        "otp-test@example.test"
                ).isEmpty()
        );
    }

    @Test
    void incorrectDestinationCannotRetrieveChallenge() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        assertTrue(
                repository.findChallengeForUpdate(
                        challenge.getChallengeId(),
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        "different@example.test"
                ).isEmpty()
        );
    }

    @Test
    void incorrectChannelCannotRetrieveChallenge() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        assertTrue(
                repository.findChallengeForUpdate(
                        challenge.getChallengeId(),
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        "otp-test@example.test"
                ).isEmpty()
        );
    }

    @Test
    void currentChallengeCanBeRetrieved() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        CustomerAuthOtpChallenge current = repository
                .findCurrentChallengeForUpdate(
                        CustomerOtpChannel.EMAIL,
                        "otp-test@example.test",
                        CustomerOtpPurpose.EMAIL_REGISTRATION
                )
                .orElseThrow();

        assertEquals(
                challenge.getChallengeId(),
                current.getChallengeId()
        );
    }

    @Test
    void invalidatedChallengeIsNotCurrent() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        challenge.setInvalidatedAt(
                challenge.getCreatedAt().plusSeconds(1)
        );

        repository.saveAndFlush(challenge);

        assertTrue(
                repository.findCurrentChallengeForUpdate(
                        CustomerOtpChannel.EMAIL,
                        "otp-test@example.test",
                        CustomerOtpPurpose.EMAIL_REGISTRATION
                ).isEmpty()
        );
    }

    @Test
    void destinationChallengeCountIsCorrect() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        long count = repository
                .countByChannelAndDestinationAndCreatedAtAfter(
                        CustomerOtpChannel.EMAIL,
                        "otp-test@example.test",
                        challenge.getCreatedAt().minusSeconds(60)
                );

        assertEquals(1L, count);
    }

    @Test
    void duplicateOutstandingChallengeIsRejected() {

        createEmailChallenge();

        assertThrows(
                DataIntegrityViolationException.class,
                this::createEmailChallenge
        );
    }

    @Test
    void replacementAllowedAfterInvalidation() {

        CustomerAuthOtpChallenge first =
                createEmailChallenge();

        first.setInvalidatedAt(
                first.getCreatedAt().plusSeconds(1)
        );

        repository.saveAndFlush(first);

        CustomerAuthOtpChallenge second =
                createEmailChallenge();

        assertNotEquals(
                first.getChallengeId(),
                second.getChallengeId()
        );
    }

    @Test
    void databaseRejectsInvalidOtpHash() {

        CustomerAuthOtpChallenge challenge =
                newChallenge(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        "otp-test@example.test"
                );

        challenge.setOtpHash("123456");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(challenge)
        );
    }

    @Test
    void databaseRejectsExpiryBeyondFiveMinutes() {

        CustomerAuthOtpChallenge challenge =
                newChallenge(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        "otp-test@example.test"
                );

        challenge.setExpiresAt(
                challenge.getCreatedAt().plusSeconds(301)
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(challenge)
        );
    }

    @Test
    void databaseRejectsAttemptsAboveMaximum() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customer_auth_otp_challenges
                        SET failed_attempts = 6
                        WHERE challenge_id = ?
                        """,
                        challenge.getChallengeId()
                )
        );
    }

    @Test
    void databaseRejectsInvalidChannelPurposeCombination() {

        CustomerAuthOtpChallenge challenge =
                newChallenge(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.MOBILE_REGISTRATION,
                        "otp-test@example.test"
                );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(challenge)
        );
    }

    @Test
    void databaseRejectsLoginWithoutCustomerIdentity() {

        CustomerAuthOtpChallenge challenge =
                newChallenge(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        "otp-test@example.test"
                );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(challenge)
        );
    }

    @Test
    void databaseRejectsDeliveredStatusWithoutTimestamp() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customer_auth_otp_challenges
                        SET delivery_status = 'DELIVERED'
                        WHERE challenge_id = ?
                        """,
                        challenge.getChallengeId()
                )
        );
    }

    @Test
    void databaseRejectsVerificationBeforeDelivery() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customer_auth_otp_challenges
                        SET verified_at = created_at
                        WHERE challenge_id = ?
                        """,
                        challenge.getChallengeId()
                )
        );
    }

    @Test
    void databaseRejectsConsumptionWithoutVerification() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.customer_auth_otp_challenges
                        SET consumed_at = created_at
                        WHERE challenge_id = ?
                        """,
                        challenge.getChallengeId()
                )
        );
    }

    @Test
    void deliveredChallengeCanBeVerifiedAndConsumed() {

        CustomerAuthOtpChallenge challenge =
                createEmailChallenge();

        Instant createdAt = challenge.getCreatedAt();

        challenge.setDeliveryStatus(
                CustomerOtpDeliveryStatus.DELIVERED
        );

        challenge.setDeliveredAt(
                createdAt.plusSeconds(1)
        );

        challenge.setVerifiedAt(
                createdAt.plusSeconds(2)
        );

        challenge.setConsumedAt(
                createdAt.plusSeconds(3)
        );

        repository.saveAndFlush(challenge);

        entityManager.clear();

        CustomerAuthOtpChallenge stored = repository
                .findById(challenge.getChallengeId())
                .orElseThrow();

        assertNotNull(stored.getVerifiedAt());
        assertNotNull(stored.getConsumedAt());

        assertTrue(
                repository.findCurrentChallengeForUpdate(
                        CustomerOtpChannel.EMAIL,
                        "otp-test@example.test",
                        CustomerOtpPurpose.EMAIL_REGISTRATION
                ).isEmpty()
        );
    }
}