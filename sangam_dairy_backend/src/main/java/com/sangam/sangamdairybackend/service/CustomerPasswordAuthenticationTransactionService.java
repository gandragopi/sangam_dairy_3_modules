package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.util.CustomerMobileNumberUtil;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Optional;

@Service
public class CustomerPasswordAuthenticationTransactionService {

    private final CustomerRepository customerRepository;

    private final CustomerAccountSecurityService accountSecurityService;

    private final CustomerPasswordSecurityService passwordSecurityService;

    private final CustomerPasswordLoginRateLimitService rateLimitService;

    private final CustomerJwtService jwtService;

    public CustomerPasswordAuthenticationTransactionService(
            CustomerRepository customerRepository,
            CustomerAccountSecurityService accountSecurityService,
            CustomerPasswordSecurityService passwordSecurityService,
            CustomerPasswordLoginRateLimitService rateLimitService,
            CustomerJwtService jwtService) {

        this.customerRepository = customerRepository;
        this.accountSecurityService = accountSecurityService;
        this.passwordSecurityService = passwordSecurityService;
        this.rateLimitService = rateLimitService;
        this.jwtService = jwtService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<CustomerLoginService.LoginResult> authenticate(
            CustomerOtpChannel channel,
            String destination,
            String password) {

        if (channel == null
                || destination == null
                || destination.isBlank()
                || destination.length() > 254) {

            return rejectWithDummyVerification(password);
        }

        String normalizedDestination;

        try {

            normalizedDestination =
                    CustomerAuthOtpLockService.normalizeDestination(
                            channel,
                            destination
                    );

        } catch (ResponseStatusException ex) {

            return rejectWithDummyVerification(password);
        }

        Optional<Customer> candidate =
                switch (channel) {

                    case EMAIL ->
                            customerRepository
                                    .findActiveVerifiedCustomerByEmail(
                                            normalizedDestination
                                    );

                    case MOBILE ->
                            customerRepository
                                    .findActiveVerifiedCustomerByPhone(
                                            CustomerMobileNumberUtil
                                                    .toLocalNumber(
                                                            normalizedDestination
                                                    )
                                    );
                };

        if (candidate.isEmpty()) {

            return rejectWithDummyVerification(password);
        }

        Customer customer =
                accountSecurityService.lockAccount(
                        candidate.get().getId()
                );

        if (!isEligible(
                customer,
                channel,
                normalizedDestination)) {

            return rejectWithDummyVerification(password);
        }

        String customerId = customer.getId();

        if (rateLimitService.isLocked(customerId)) {

            return rejectWithDummyVerification(password);
        }

        if (!passwordSecurityService
                .isValidLoginPassword(password)) {

            passwordSecurityService
                    .performDummyVerification(password);

            rateLimitService.recordFailure(customerId);

            return Optional.empty();
        }

        if (!passwordSecurityService.matches(
                password,
                customer.getPassword())) {

            rateLimitService.recordFailure(customerId);

            return Optional.empty();
        }

        rateLimitService.resetFailures(customerId);

        String token = jwtService.generateToken(customer);

        return Optional.of(
                new CustomerLoginService.LoginResult(
                        true,
                        customer.getId(),
                        customer.getName(),
                        hasVerifiedEmail(customer)
                                ? customer.getEmail()
                                : null,
                        hasVerifiedMobile(customer)
                                ? customer.getPhone()
                                : null,
                        token,
                        "Bearer",
                        jwtService.getTokenValiditySeconds(),
                        "Login successful."
                )
        );
    }

    private boolean isEligible(
            Customer customer,
            CustomerOtpChannel channel,
            String normalizedDestination) {

        if (customer == null
                || !Boolean.TRUE.equals(customer.getActive())
                || customer.getTokenVersion() < 0) {

            return false;
        }

        return switch (channel) {

            case EMAIL ->
                    hasVerifiedEmail(customer)
                            && customer.getEmail()
                                    .trim()
                                    .toLowerCase(Locale.ROOT)
                                    .equals(normalizedDestination);

            case MOBILE ->
                    hasVerifiedMobile(customer)
                            && customer.getPhone().equals(
                                    CustomerMobileNumberUtil
                                            .toLocalNumber(
                                                    normalizedDestination
                                            )
                            );
        };
    }

    private static boolean hasVerifiedEmail(
            Customer customer) {

        return customer.isEmailVerified()
                && customer.getEmailVerifiedAt() != null
                && customer.getEmail() != null
                && !customer.getEmail().isBlank();
    }

    private static boolean hasVerifiedMobile(
            Customer customer) {

        return customer.isMobileVerified()
                && customer.getMobileVerifiedAt() != null
                && customer.getPhone() != null
                && !customer.getPhone().isBlank();
    }

    private Optional<CustomerLoginService.LoginResult>
    rejectWithDummyVerification(String password) {

        passwordSecurityService
                .performDummyVerification(password);

        return Optional.empty();
    }
}
