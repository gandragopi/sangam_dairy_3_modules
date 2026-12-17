package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.entity.Subscription;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.repository.SubscriptionRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

@Service
public class CustomerSubscriptionService {

    private static final int MAX_QUANTITY = 100;

    private static final BigDecimal MAX_UNIT_PRICE =
            new BigDecimal("99999999.99");

    private static final ZoneId BUSINESS_ZONE =
            ZoneId.of("Asia/Kolkata");

    private static final Set<String> ALLOWED_FREQUENCIES =
            Set.of("DAILY", "ALTERNATE", "WEEKLY");

    private static final Set<String> ALLOWED_STATUSES =
            Set.of("ACTIVE", "PAUSED", "CANCELLED");

    private final SubscriptionRepository subscriptionRepository;

    private final ProductRepository productRepository;

    private final CustomerOwnershipService ownershipService;

    private final CustomerMutationSecurityService mutationSecurityService;

    private final ProductPricingService pricingService;

    public CustomerSubscriptionService(
            SubscriptionRepository subscriptionRepository,
            ProductRepository productRepository,
            CustomerOwnershipService ownershipService,
            CustomerMutationSecurityService mutationSecurityService,
            ProductPricingService pricingService) {

        this.subscriptionRepository = subscriptionRepository;
        this.productRepository = productRepository;
        this.ownershipService = ownershipService;
        this.mutationSecurityService = mutationSecurityService;
        this.pricingService = pricingService;
    }

    @Transactional(readOnly = true)
    public List<Subscription> getSubscriptions(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        return subscriptionRepository
                .findByCustomerIdOrderByIdDesc(customerId);
    }

    @Transactional
    public Subscription createSubscription(
            Jwt jwt,
            String requestedCustomerKey,
            Long productId,
            String packSize,
            Integer quantity,
            String frequency,
            LocalDateTime startDate) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        ownershipService.requireVerifiedMobile(jwt);

        mutationSecurityService
                .lockAuthenticatedCustomer(jwt);

        validateProductId(productId);
        validateQuantity(quantity);
        validateFrequency(frequency);
        validateStartDate(startDate);

        Product product =
                requireAvailableProduct(productId);

        BigDecimal price =
                pricingService.resolveProductPrice(
                        product,
                        packSize
                );

        if (price.compareTo(MAX_UNIT_PRICE) > 0) {
            throw badRequest("Invalid product price.");
        }

        String productName = product.getName();

        if (productName == null
                || productName.isBlank()
                || productName.length() > 255) {

            throw badRequest("Invalid product details.");
        }

        Subscription subscription = new Subscription();

        subscription.setCustomerId(customerId);
        subscription.setCustomerKey(customerId);
        subscription.setProductId(productId);
        subscription.setProductName(productName);

        subscription.setPackSize(
                pricingService.normalizePackSize(packSize)
        );

        subscription.setQuantity(quantity);
        subscription.setFrequency(frequency);
        subscription.setPrice(price);
        subscription.setStatus("ACTIVE");
        subscription.setStartDate(startDate);

        subscription.setCreatedAt(
                LocalDateTime.now(BUSINESS_ZONE)
        );

        return subscriptionRepository
                .saveAndFlush(subscription);
    }

    @Transactional
    public Subscription updateStatus(
            Jwt jwt,
            Long subscriptionId,
            String requestedStatus) {

        String customerId =
                mutationSecurityService
                        .lockAuthenticatedCustomer(jwt);

        validateSubscriptionId(subscriptionId);

        if (requestedStatus == null
                || !ALLOWED_STATUSES.contains(requestedStatus)) {

            throw badRequest("Invalid subscription status.");
        }

        Subscription subscription =
                subscriptionRepository
                        .findByIdAndCustomerId(
                                subscriptionId,
                                customerId
                        )
                        .orElseThrow(
                                CustomerSubscriptionService::notFound
                        );

        String currentStatus = subscription.getStatus();

        if (requestedStatus.equals(currentStatus)) {
            return subscription;
        }

        if ("CANCELLED".equals(currentStatus)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cancelled subscriptions cannot be modified."
            );
        }

        if (!"ACTIVE".equals(currentStatus)
                && !"PAUSED".equals(currentStatus)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid subscription state."
            );
        }

        if ("ACTIVE".equals(requestedStatus)) {

            ownershipService.requireVerifiedMobile(jwt);

            Product product =
                    requireAvailableProduct(
                            subscription.getProductId()
                    );

            BigDecimal currentPrice =
                    pricingService.resolveProductPrice(
                            product,
                            subscription.getPackSize()
                    );

            if (subscription.getPrice() == null
                    || currentPrice.compareTo(
                            subscription.getPrice()
                    ) != 0) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Subscription price has changed."
                );
            }
        }

        subscription.setStatus(requestedStatus);

        return subscriptionRepository
                .saveAndFlush(subscription);
    }

    @Transactional
    public void cancelSubscription(
            Jwt jwt,
            Long subscriptionId) {

        updateStatus(
                jwt,
                subscriptionId,
                "CANCELLED"
        );
    }

    private Product requireAvailableProduct(Long productId) {

        validateProductId(productId);

        Product product =
                productRepository.findById(productId)
                        .orElseThrow(
                                CustomerSubscriptionService::productNotFound
                        );

        if (!Boolean.TRUE.equals(product.getActive())) {
            throw productNotFound();
        }

        return product;
    }

    private static void validateProductId(Long id) {

        if (id == null || id <= 0) {
            throw badRequest("Invalid product ID.");
        }
    }

    private static void validateSubscriptionId(Long id) {

        if (id == null || id <= 0) {
            throw badRequest("Invalid subscription ID.");
        }
    }

    private static void validateQuantity(Integer quantity) {

        if (quantity == null
                || quantity < 1
                || quantity > MAX_QUANTITY) {

            throw badRequest("Invalid subscription quantity.");
        }
    }

    private static void validateFrequency(String frequency) {

        if (frequency == null
                || !ALLOWED_FREQUENCIES.contains(frequency)) {

            throw badRequest("Invalid subscription frequency.");
        }
    }

    private static void validateStartDate(
            LocalDateTime startDate) {

        if (startDate == null) {
            throw badRequest("Subscription start date is required.");
        }

        LocalDate today = LocalDate.now(BUSINESS_ZONE);

        if (startDate.toLocalDate().isBefore(today)) {

            throw badRequest(
                    "Subscription start date cannot be in the past."
            );
        }
    }

    private static ResponseStatusException badRequest(
            String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    private static ResponseStatusException notFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Subscription not found."
        );
    }

    private static ResponseStatusException productNotFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Product not available."
        );
    }
}