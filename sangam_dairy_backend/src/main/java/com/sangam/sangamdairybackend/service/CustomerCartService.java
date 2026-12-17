package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.CartItem;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.CartItemRepository;
import com.sangam.sangamdairybackend.repository.ProductRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CustomerCartService {

    private static final int MAX_ITEM_QUANTITY = 100;

    private static final int MAX_CART_ITEMS = 100;

    private static final BigDecimal MAX_UNIT_PRICE =
            new BigDecimal("99999999.99");

    private final CartItemRepository cartItemRepository;

    private final ProductRepository productRepository;

    private final CustomerOwnershipService ownershipService;

    private final CustomerAccountSecurityService accountSecurityService;

    private final ProductPricingService pricingService;

    public CustomerCartService(
            CartItemRepository cartItemRepository,
            ProductRepository productRepository,
            CustomerOwnershipService ownershipService,
            CustomerAccountSecurityService accountSecurityService,
            ProductPricingService pricingService) {

        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.ownershipService = ownershipService;
        this.accountSecurityService = accountSecurityService;
        this.pricingService = pricingService;
    }

    @Transactional(readOnly = true)
    public List<CartItem> getCart(
            Jwt jwt,
            String requestedCartKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCartKey
                );

        return cartItemRepository
                .findByCustomerIdOrderByIdAsc(customerId);
    }

    @Transactional
    public CartItem addItem(
            Jwt jwt,
            String requestedCartKey,
            Long productId,
            String packSize,
            Integer quantity) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCartKey
                );

        validateProductId(productId);
        validateQuantity(quantity);

        lockAuthenticatedCustomer(jwt, customerId);

        Product product = requireAvailableProduct(productId);

        BigDecimal price = resolvePrice(product, packSize);

        String normalizedPackSize =
                pricingService.normalizePackSize(packSize);

        CartItem item = cartItemRepository
                .findByCustomerIdAndProductIdAndPackSize(
                        customerId,
                        productId,
                        normalizedPackSize
                )
                .orElse(null);

        if (item == null) {

            if (cartItemRepository.countByCustomerId(customerId)
                    >= MAX_CART_ITEMS) {

                throw badRequest("Cart item limit reached.");
            }

            item = new CartItem();

            item.setCustomerId(customerId);
            item.setCartKey(customerId);
            item.setProductId(productId);
            item.setPackSize(normalizedPackSize);
            item.setQuantity(quantity);

        } else {

            Integer existingQuantity = item.getQuantity();

            validateQuantity(existingQuantity);

            long combinedQuantity =
                    (long) existingQuantity + quantity;

            if (combinedQuantity > MAX_ITEM_QUANTITY) {

                throw badRequest("Cart quantity limit exceeded.");
            }

            item.setQuantity((int) combinedQuantity);
        }

        applyProductDetails(item, product, price);

        return cartItemRepository.saveAndFlush(item);
    }

    @Transactional
    public CartItem updateQuantity(
            Jwt jwt,
            Long itemId,
            Integer quantity) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        validateItemId(itemId);
        validateQuantity(quantity);

        lockAuthenticatedCustomer(jwt, customerId);

        CartItem item = cartItemRepository
                .findByIdAndCustomerId(
                        itemId,
                        customerId
                )
                .orElseThrow(
                        CustomerCartService::itemNotFound
                );

        Product product =
                requireAvailableProduct(item.getProductId());

        BigDecimal price =
                resolvePrice(product, item.getPackSize());

        item.setQuantity(quantity);

        applyProductDetails(item, product, price);

        return cartItemRepository.saveAndFlush(item);
    }

    @Transactional
    public void removeItem(
            Jwt jwt,
            Long itemId) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        validateItemId(itemId);

        lockAuthenticatedCustomer(jwt, customerId);

        int deleted = cartItemRepository.deleteOwnedCartItem(
                itemId,
                customerId
        );

        if (deleted != 1) {

            throw itemNotFound();
        }
    }

    @Transactional
    public void clearCart(
            Jwt jwt,
            String requestedCartKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCartKey
                );

        lockAuthenticatedCustomer(jwt, customerId);

        cartItemRepository.deleteOwnedCart(customerId);
    }

    private void lockAuthenticatedCustomer(
            Jwt jwt,
            String customerId) {

        Customer customer =
                accountSecurityService.lockAccount(customerId);

        Object versionClaim =
                jwt.getClaims().get("tokenVersion");

        if (!Boolean.TRUE.equals(customer.getActive())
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

    private Product requireAvailableProduct(Long productId) {

        validateProductId(productId);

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

        return product;
    }

    private BigDecimal resolvePrice(
            Product product,
            String packSize) {

        BigDecimal price =
                pricingService.resolveProductPrice(
                        product,
                        packSize
                );

        if (price.compareTo(MAX_UNIT_PRICE) > 0) {

            throw badRequest("Invalid product price.");
        }

        return price;
    }

    private void applyProductDetails(
            CartItem item,
            Product product,
            BigDecimal price) {

        String name = product.getName();

        String image = product.getImage();

        if (name == null
                || name.isBlank()
                || name.length() > 255
                || (image != null && image.length() > 255)) {

            throw badRequest("Invalid product details.");
        }

        item.setProductName(name);
        item.setImage(image);
        item.setPrice(price);
    }

    private static void validateProductId(Long productId) {

        if (productId == null || productId <= 0) {

            throw badRequest("Invalid product ID.");
        }
    }

    private static void validateItemId(Long itemId) {

        if (itemId == null || itemId <= 0) {

            throw badRequest("Invalid cart item ID.");
        }
    }

    private static void validateQuantity(Integer quantity) {

        if (quantity == null
                || quantity < 1
                || quantity > MAX_ITEM_QUANTITY) {

            throw badRequest("Invalid cart quantity.");
        }
    }

    private static ResponseStatusException badRequest(
            String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    private static ResponseStatusException itemNotFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Cart item not found."
        );
    }
}