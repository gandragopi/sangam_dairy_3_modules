package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.util.CustomerMobileNumberUtil;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerAuthOtpLockService {

    private final EntityManager entityManager;

    public CustomerAuthOtpLockService(
            EntityManager entityManager) {

        this.entityManager = entityManager;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String lockDestination(
            CustomerOtpChannel channel,
            String requestedDestination) {

        String destination = normalizeDestination(
                channel,
                requestedDestination
        );

        entityManager.createNativeQuery("""
                INSERT INTO public.customer_auth_otp_locks (
                    channel,
                    destination
                )
                VALUES (
                    :channel,
                    :destination
                )
                ON CONFLICT (channel, destination)
                DO NOTHING
                """)
                .setParameter("channel", channel.name())
                .setParameter("destination", destination)
                .executeUpdate();

        entityManager.createNativeQuery("""
                SELECT destination
                FROM public.customer_auth_otp_locks
                WHERE channel = :channel
                  AND destination = :destination
                FOR UPDATE
                """)
                .setParameter("channel", channel.name())
                .setParameter("destination", destination)
                .getSingleResult();

        return destination;
    }

    public static String normalizeDestination(
            CustomerOtpChannel channel,
            String destination) {

        if (channel == null) {
            throw new IllegalArgumentException(
                    "OTP channel is required"
            );
        }

        return switch (channel) {

            case EMAIL ->
                    CustomerOtpTransactionService.normalizeEmail(
                            destination
                    );

            case MOBILE ->
                    CustomerMobileNumberUtil.normalize(
                            destination
                    );
        };
    }
}