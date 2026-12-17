package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class CustomerAccountSecurityService {

    private final CustomerRepository customerRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public CustomerAccountSecurityService(
            CustomerRepository customerRepository) {

        this.customerRepository = customerRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Customer lockAccount(String customerId) {

        if (customerId == null || customerId.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid customer account."
            );
        }

        Customer customer =
                customerRepository
                        .findCustomerByIdForUpdate(customerId)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "Invalid customer account."
                                )
                        );

        entityManager.refresh(
                customer,
                LockModeType.PESSIMISTIC_WRITE
        );

        return customer;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void invalidateAuthentication(String customerId) {

        Customer customer = lockAccount(customerId);

        invalidateLockedAccount(customer);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordPasswordChange(
            String customerId,
            String encodedPassword) {

        if (encodedPassword == null
                || !encodedPassword.matches(
                        "^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$")) {

            throw new IllegalArgumentException(
                    "A valid BCrypt password hash is required."
            );
        }

        Customer customer = lockAccount(customerId);

        if (!Boolean.TRUE.equals(customer.getActive())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid customer account."
            );
        }

        customer.setPassword(encodedPassword);

        customer.setPasswordChangedAt(currentTime());

        invalidateLockedAccount(customer);
    }

    private void invalidateLockedAccount(
            Customer customer) {

        customer.incrementTokenVersion();

        customerRepository.saveAndFlush(customer);

        entityManager.createQuery("""
                UPDATE CustomerAuthOtpChallenge c
                SET c.invalidatedAt =
                    CASE
                        WHEN c.createdAt > :now
                        THEN c.createdAt
                        ELSE :now
                    END
                WHERE c.customerId = :customerId
                  AND c.invalidatedAt IS NULL
                  AND c.consumedAt IS NULL
                """)
                .setParameter(
                        "customerId",
                        customer.getId()
                )
                .setParameter(
                        "now",
                        currentTime()
                )
                .executeUpdate();
    }

    private static Instant currentTime() {

        return Instant.now()
                .truncatedTo(ChronoUnit.MICROS);
    }
}