package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerPasswordAuthenticationService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    CustomerPasswordAuthenticationService.class
            );

    private static final String INVALID_CREDENTIALS =
            "Invalid credentials.";

    private static final String SERVICE_UNAVAILABLE =
            "Authentication service is temporarily unavailable.";

    private final CustomerPasswordAuthenticationTransactionService
            transactionService;

    public CustomerPasswordAuthenticationService(
            CustomerPasswordAuthenticationTransactionService
                    transactionService) {

        this.transactionService = transactionService;
    }

    @Transactional(propagation = Propagation.NEVER)
    public CustomerLoginService.LoginResult loginWithPassword(
            PasswordLoginRequest request) {

        if (request == null) {

            throw invalidCredentials();
        }

        try {

            return transactionService.authenticate(
                    request.channel(),
                    request.destination(),
                    request.password()
            ).orElseThrow(
                    CustomerPasswordAuthenticationService
                            ::invalidCredentials
            );

        } catch (DataAccessException | TransactionException exception) {

            LOGGER.error(
                    "Customer password authentication transaction failed."
            );

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    SERVICE_UNAVAILABLE
            );
        }
    }

    private static ResponseStatusException invalidCredentials() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                INVALID_CREDENTIALS
        );
    }

    public record PasswordLoginRequest(
            CustomerOtpChannel channel,
            String destination,
            String password) {

        @Override
        public String toString() {

            return "PasswordLoginRequest[REDACTED]";
        }
    }
}
