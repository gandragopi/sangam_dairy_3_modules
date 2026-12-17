package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Notification;
import com.sangam.sangamdairybackend.repository.NotificationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class CustomerNotificationService {

    private final NotificationRepository notificationRepository;

    private final CustomerOwnershipService ownershipService;

    private final CustomerMutationSecurityService mutationSecurityService;

    public CustomerNotificationService(
            NotificationRepository notificationRepository,
            CustomerOwnershipService ownershipService,
            CustomerMutationSecurityService mutationSecurityService) {

        this.notificationRepository = notificationRepository;
        this.ownershipService = ownershipService;
        this.mutationSecurityService = mutationSecurityService;
    }

    @Transactional(readOnly = true)
    public List<Notification> getNotifications(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        return notificationRepository
                .findByCustomerIdOrderByIdDesc(customerId);
    }

    @Transactional
    public Notification markAsRead(
            Jwt jwt,
            Long notificationId) {

        String customerId =
                mutationSecurityService
                        .lockAuthenticatedCustomer(jwt);

        validateId(notificationId);

        Notification notification =
                notificationRepository
                        .findByIdAndCustomerId(
                                notificationId,
                                customerId
                        )
                        .orElseThrow(
                                CustomerNotificationService::notFound
                        );

        notification.setReadStatus(true);

        return notificationRepository
                .saveAndFlush(notification);
    }

    @Transactional
    public void deleteNotification(
            Jwt jwt,
            Long notificationId) {

        String customerId =
                mutationSecurityService
                        .lockAuthenticatedCustomer(jwt);

        validateId(notificationId);

        int deleted =
                notificationRepository.deleteOwnedNotification(
                        notificationId,
                        customerId
                );

        if (deleted != 1) {
            throw notFound();
        }
    }

    private static void validateId(Long id) {

        if (id == null || id <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid notification ID."
            );
        }
    }

    private static ResponseStatusException notFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Notification not found."
        );
    }
}