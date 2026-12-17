package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.repository.ProductRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class CustomerOrderService {

    private static final int MAX_ORDER_ITEMS = 100;

    private static final int MAX_ITEM_QUANTITY = 100;

    private static final BigDecimal MAX_ORDER_TOTAL =
            new BigDecimal("99999999.99");

    private static final BigDecimal MAX_UNIT_PRICE =
            new BigDecimal("99999999.99");

    private final OrderRepository orderRepository;

    private final ProductRepository productRepository;

    private final OrderService orderService;

    private final CustomerOwnershipService ownershipService;

    private final CustomerAccountSecurityService accountSecurityService;

    private final ProductPricingService pricingService;

    public CustomerOrderService(
            OrderRepository orderRepository,
            ProductRepository productRepository,
            OrderService orderService,
            CustomerOwnershipService ownershipService,
            CustomerAccountSecurityService accountSecurityService,
            ProductPricingService pricingService) {

        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.orderService = orderService;
        this.ownershipService = ownershipService;
        this.accountSecurityService = accountSecurityService;
        this.pricingService = pricingService;
    }

    @Transactional(readOnly = true)
    public List<Order> getOrders(Jwt jwt) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        return orderRepository
                .findByCustomerIdOrderByIdDesc(customerId);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderDetails(
            Jwt jwt,
            Long orderId) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        if (orderId == null || orderId <= 0) {

            throw badRequest("Invalid order ID.");
        }

        return orderService.getOwnedOrderDetails(
                orderId,
                customerId
        );
    }

    @Transactional(readOnly = true)
    public List<Order> getOrdersByPhone(
            Jwt jwt,
            String requestedPhone) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        String verifiedPhone =
                ownershipService.requireVerifiedMobile(jwt);

        if (!verifiedPhone.equals(requestedPhone)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Access denied."
            );
        }

        return orderRepository
                .findByCustomerIdAndCustomerPhoneOrderByIdDesc(
                        customerId,
                        verifiedPhone
                );
    }

    @Transactional
    public Order createOrder(
            Jwt jwt,
            OrderCreateRequest request) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        String verifiedPhone =
                ownershipService.requireVerifiedMobile(jwt);

        if (request == null) {

            throw badRequest("Order request is required.");
        }

        Customer customer =
                accountSecurityService.lockAccount(customerId);

        validateAuthenticatedAccount(
                jwt,
                customer,
                verifiedPhone
        );

        String name = customer.getName();

        if (name == null
                || name.isBlank()
                || name.length() > 255) {

            throw badRequest("Invalid customer details.");
        }

        String address = request.getAddress();

        if (address == null
                || address.isBlank()
                || address.length() > 255) {

            throw badRequest("Invalid delivery address.");
        }

        String paymentMethod =
                validatePaymentMethod(
                        request.getPaymentMethod()
                );

        List<OrderCreateRequest.OrderItemRequest> requestedItems =
                request.getItems();

        if (requestedItems == null
                || requestedItems.isEmpty()
                || requestedItems.size() > MAX_ORDER_ITEMS) {

            throw badRequest("Invalid order items.");
        }

        List<OrderCreateRequest.OrderItemRequest> verifiedItems =
                new ArrayList<>();

        Set<String> itemKeys = new HashSet<>();

        BigDecimal subtotal = BigDecimal.ZERO;

        for (OrderCreateRequest.OrderItemRequest requestedItem
                : requestedItems) {

            validateItem(requestedItem);

            Long productId = requestedItem.getProductId();

            Product product = productRepository.findById(productId)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.NOT_FOUND,
                                    "Product not available."
                            )
                    );

            if (!Boolean.TRUE.equals(product.getActive())) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not available."
                );
            }

            String normalizedPackSize =
                    pricingService.normalizePackSize(
                            requestedItem.getPackSize()
                    );

            String itemKey =
                    productId + ":" + normalizedPackSize;

            if (!itemKeys.add(itemKey)) {

                throw badRequest("Duplicate order item.");
            }

            BigDecimal actualPrice;

            try {

                actualPrice =
                        pricingService.resolveProductPrice(
                                product,
                                requestedItem.getPackSize()
                        );

            } catch (IllegalArgumentException exception) {

                throw badRequest("Invalid product or pack size.");
            }

            if (actualPrice.compareTo(MAX_UNIT_PRICE) > 0) {

                throw badRequest("Invalid product price.");
            }

            if (requestedItem.getPrice().compareTo(actualPrice) != 0) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Product price has changed."
                );
            }

            String productName = product.getName();

            String image = product.getImage();

            if (productName == null
                    || productName.isBlank()
                    || productName.length() > 255
                    || (image != null && image.length() > 255)) {

                throw badRequest("Invalid product details.");
            }

            OrderCreateRequest.OrderItemRequest verifiedItem =
                    new OrderCreateRequest.OrderItemRequest();

            verifiedItem.setProductId(productId);
            verifiedItem.setProductName(productName);
            verifiedItem.setImage(image);
            verifiedItem.setPackSize(normalizedPackSize);
            verifiedItem.setPrice(actualPrice);
            verifiedItem.setQuantity(
                    requestedItem.getQuantity()
            );

            verifiedItems.add(verifiedItem);

            subtotal = subtotal.add(
                    actualPrice.multiply(
                            BigDecimal.valueOf(
                                    requestedItem.getQuantity()
                            )
                    )
            );

            if (subtotal.compareTo(MAX_ORDER_TOTAL) > 0) {

                throw badRequest("Order total limit exceeded.");
            }
        }

        BigDecimal deliveryFee =
                subtotal.compareTo(new BigDecimal("500.00")) >= 0
                        ? BigDecimal.ZERO
                        : new BigDecimal("40.00");

        BigDecimal total = subtotal.add(deliveryFee);

        if (total.compareTo(MAX_ORDER_TOTAL) > 0) {

            throw badRequest("Order total limit exceeded.");
        }

        Double requestedTotal = request.getTotalAmount();

        if (requestedTotal == null
                || !Double.isFinite(requestedTotal)
                || BigDecimal.valueOf(requestedTotal)
                        .compareTo(total) != 0) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Order total has changed."
            );
        }

        OrderCreateRequest verifiedRequest =
                new OrderCreateRequest();

        verifiedRequest.setCustomerName(name);
        verifiedRequest.setPhone(verifiedPhone);
        verifiedRequest.setAddress(address.trim());
        verifiedRequest.setPaymentMethod(paymentMethod);
        verifiedRequest.setPaymentStatus("PENDING");
        verifiedRequest.setTransactionId(null);
        verifiedRequest.setOrderKey(null);
        verifiedRequest.setTotalAmount(total.doubleValue());
        verifiedRequest.setItems(verifiedItems);

        return orderService.createOwnedOrder(
                verifiedRequest,
                customerId
        );
    }

    private void validateAuthenticatedAccount(
            Jwt jwt,
            Customer customer,
            String verifiedPhone) {

        Object versionClaim =
                jwt.getClaims().get("tokenVersion");

        if (!Boolean.TRUE.equals(customer.getActive())
                || !customer.isMobileVerified()
                || customer.getMobileVerifiedAt() == null
                || !verifiedPhone.equals(customer.getPhone())
                || !(versionClaim instanceof Long
                     || versionClaim instanceof Integer)
                || ((Number) versionClaim).longValue()
                        != customer.getTokenVersion()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid customer account."
            );
        }
    }

    private static void validateItem(
            OrderCreateRequest.OrderItemRequest item) {

        if (item == null
                || item.getProductId() == null
                || item.getProductId() <= 0
                || item.getQuantity() == null
                || item.getQuantity() < 1
                || item.getQuantity() > MAX_ITEM_QUANTITY
                || item.getPackSize() == null
                || item.getPackSize().isBlank()
                || item.getPackSize().length() > 255
                || item.getPrice() == null
                || item.getPrice().signum() <= 0
                || item.getPrice().compareTo(MAX_UNIT_PRICE) > 0) {

            throw badRequest("Invalid order item.");
        }
    }

    private static String validatePaymentMethod(
            String paymentMethod) {

        if (paymentMethod == null
                || paymentMethod.isBlank()) {

            throw badRequest("Payment method is required.");
        }

        if ("Cash on Delivery".equalsIgnoreCase(
                paymentMethod.trim())) {

            return "Cash on Delivery";
        }

        throw badRequest(
                "Selected payment method is not available."
        );
    }

    private static ResponseStatusException badRequest(
            String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }
}