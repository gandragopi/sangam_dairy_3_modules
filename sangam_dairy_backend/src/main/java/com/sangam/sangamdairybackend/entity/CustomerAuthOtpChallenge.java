package com.sangam.sangamdairybackend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.enums.CustomerOtpDeliveryStatus;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "customer_auth_otp_challenges",
        schema = "public"
)
public class CustomerAuthOtpChallenge {

    @Id
    @Column(
            name = "challenge_id",
            nullable = false,
            updatable = false
    )
    private UUID challengeId = UUID.randomUUID();

    @Column(
            name = "customer_id",
            length = 255,
            updatable = false
    )
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "channel",
            nullable = false,
            length = 10,
            updatable = false
    )
    private CustomerOtpChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "purpose",
            nullable = false,
            length = 30,
            updatable = false
    )
    private CustomerOtpPurpose purpose;

    @JsonIgnore
    @Column(
            name = "destination",
            nullable = false,
            length = 254,
            updatable = false
    )
    private String destination;

    @JsonIgnore
    @Column(
            name = "otp_hash",
            nullable = false,
            length = 64,
            updatable = false
    )
    private String otpHash;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "delivery_status",
            nullable = false,
            length = 20
    )
    private CustomerOtpDeliveryStatus deliveryStatus =
            CustomerOtpDeliveryStatus.PENDING;

    @Column(
            name = "failed_attempts",
            nullable = false
    )
    private int failedAttempts = 0;

    @Column(
            name = "max_attempts",
            nullable = false,
            updatable = false
    )
    private int maxAttempts = 5;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(
            name = "expires_at",
            nullable = false,
            updatable = false
    )
    private Instant expiresAt;

    @Column(
            name = "resend_available_at",
            nullable = false,
            updatable = false
    )
    private Instant resendAvailableAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    @JsonIgnore
    @Column(
            name = "verification_token_hash",
            length = 64
    )
    private String verificationTokenHash;

    @Column(name = "verification_token_expires_at")
    private Instant verificationTokenExpiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    public CustomerAuthOtpChallenge() {
    }

    public UUID getChallengeId() {
        return challengeId;
    }

    public void setChallengeId(UUID challengeId) {
        this.challengeId = challengeId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

    public CustomerOtpChannel getChannel() {
        return channel;
    }

    public void setChannel(CustomerOtpChannel channel) {
        this.channel = channel;
    }

    public CustomerOtpPurpose getPurpose() {
        return purpose;
    }

    public void setPurpose(CustomerOtpPurpose purpose) {
        this.purpose = purpose;
    }

    @JsonIgnore
    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    @JsonIgnore
    public String getOtpHash() {
        return otpHash;
    }

    public void setOtpHash(String otpHash) {
        this.otpHash = otpHash;
    }

    public CustomerOtpDeliveryStatus getDeliveryStatus() {
        return deliveryStatus;
    }

    public void setDeliveryStatus(
            CustomerOtpDeliveryStatus deliveryStatus) {

        this.deliveryStatus = deliveryStatus;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public void setFailedAttempts(int failedAttempts) {
        this.failedAttempts = failedAttempts;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getResendAvailableAt() {
        return resendAvailableAt;
    }

    public void setResendAvailableAt(
            Instant resendAvailableAt) {

        this.resendAvailableAt = resendAvailableAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(Instant verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public Instant getInvalidatedAt() {
        return invalidatedAt;
    }

    public void setInvalidatedAt(Instant invalidatedAt) {
        this.invalidatedAt = invalidatedAt;
    }

    @JsonIgnore
    public String getVerificationTokenHash() {
        return verificationTokenHash;
    }

    public void setVerificationTokenHash(
            String verificationTokenHash) {

        this.verificationTokenHash =
                verificationTokenHash;
    }

    public Instant getVerificationTokenExpiresAt() {
        return verificationTokenExpiresAt;
    }

    public void setVerificationTokenExpiresAt(
            Instant verificationTokenExpiresAt) {

        this.verificationTokenExpiresAt =
                verificationTokenExpiresAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public void setConsumedAt(Instant consumedAt) {
        this.consumedAt = consumedAt;
    }
}