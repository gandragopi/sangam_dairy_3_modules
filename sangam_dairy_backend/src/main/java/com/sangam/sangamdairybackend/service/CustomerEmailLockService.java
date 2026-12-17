package com.sangam.sangamdairybackend.service;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class CustomerEmailLockService {

    private final EntityManager entityManager;

    public CustomerEmailLockService(
            EntityManager entityManager) {

        this.entityManager = entityManager;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockEmail(String email) {

        if (email == null
                || email.isBlank()
                || email.length() > 254
                || !email.equals(
                        email.trim().toLowerCase(Locale.ROOT))
                || email.chars().anyMatch(
                        Character::isISOControl)) {

            throw new IllegalArgumentException(
                    "Invalid normalized email address");
        }

        entityManager.createNativeQuery("""
                INSERT INTO public.customer_email_otp_locks (email)
                VALUES (:email)
                ON CONFLICT (email) DO NOTHING
                """)
                .setParameter("email", email)
                .executeUpdate();

        entityManager.createNativeQuery("""
                SELECT email
                FROM public.customer_email_otp_locks
                WHERE email = :email
                FOR UPDATE
                """)
                .setParameter("email", email)
                .getSingleResult();
    }
}