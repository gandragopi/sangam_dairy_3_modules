package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.WalletTransaction;
import com.sangam.sangamdairybackend.repository.WalletTransactionRepository;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CustomerWalletService {

    private final WalletTransactionRepository walletRepository;

    private final CustomerOwnershipService ownershipService;

    public CustomerWalletService(
            WalletTransactionRepository walletRepository,
            CustomerOwnershipService ownershipService) {

        this.walletRepository = walletRepository;
        this.ownershipService = ownershipService;
    }

    @Transactional(readOnly = true)
    public List<WalletTransaction> getTransactions(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        return walletRepository
                .findByCustomerIdOrderByIdDesc(customerId);
    }
}