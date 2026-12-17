package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.repository.ReferralRepository;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class CustomerReferralService {

    private final ReferralRepository referralRepository;

    private final CustomerOwnershipService ownershipService;

    public CustomerReferralService(
            ReferralRepository referralRepository,
            CustomerOwnershipService ownershipService) {

        this.referralRepository = referralRepository;
        this.ownershipService = ownershipService;
    }

    @Transactional(readOnly = true)
    public List<ReferralResponse> getReferrals(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        return referralRepository
                .findByReferrerCustomerIdOrderByIdDesc(customerId)
                .stream()
                .map(referral -> new ReferralResponse(
                        referral.getId(),
                        referral.getReferrerKey(),
                        referral.getReferralCode(),
                        referral.getStatus(),
                        referral.getCreatedAt()
                ))
                .toList();
    }

    public record ReferralResponse(
            Long id,
            String referrerKey,
            String referralCode,
            String status,
            LocalDateTime createdAt
    ) {}
}