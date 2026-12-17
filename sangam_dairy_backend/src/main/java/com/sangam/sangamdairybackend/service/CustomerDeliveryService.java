package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.DeliverySchedule;
import com.sangam.sangamdairybackend.repository.DeliveryScheduleRepository;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CustomerDeliveryService {

    private final DeliveryScheduleRepository deliveryRepository;

    private final CustomerOwnershipService ownershipService;

    public CustomerDeliveryService(
            DeliveryScheduleRepository deliveryRepository,
            CustomerOwnershipService ownershipService) {

        this.deliveryRepository = deliveryRepository;
        this.ownershipService = ownershipService;
    }

    @Transactional(readOnly = true)
    public List<DeliverySchedule> getDeliveries(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        return deliveryRepository
                .findByCustomerIdOrderByDeliveryDateAscIdAsc(
                        customerId
                );
    }
}