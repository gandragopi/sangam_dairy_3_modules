package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.CartItem;
import com.sangam.sangamdairybackend.service.CustomerCartService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CustomerCartService cartService;

    public CartController(
            CustomerCartService cartService) {

        this.cartService = cartService;
    }

    @GetMapping("/{cartKey}")
    public ResponseEntity<List<CartItem>> getCart(
            @PathVariable String cartKey,
            @AuthenticationPrincipal Jwt jwt) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(
                        cartService.getCart(jwt, cartKey)
                );
    }

    @PostMapping
    public ResponseEntity<CartItem> addToCart(
            @Valid @RequestBody AddCartItemRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        CartItem item = cartService.addItem(
                jwt,
                request.cartKey(),
                request.productId(),
                request.packSize(),
                request.quantity()
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(item);
    }

    @PutMapping("/{id}")
    public ResponseEntity<CartItem> updateQuantity(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCartQuantityRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        CartItem item = cartService.updateQuantity(
                jwt,
                id,
                request.quantity()
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(item);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> removeFromCart(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        cartService.removeItem(jwt, id);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @DeleteMapping("/clear/{cartKey}")
    public ResponseEntity<Void> clearCart(
            @PathVariable String cartKey,
            @AuthenticationPrincipal Jwt jwt) {

        cartService.clearCart(jwt, cartKey);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    public record AddCartItemRequest(

            @Size(max = 255)
            String cartKey,

            @NotNull
            @Positive
            Long productId,

            @NotBlank
            @Size(max = 255)
            String packSize,

            @NotNull
            @Min(1)
            @Max(100)
            Integer quantity) {

        @Override
        public String toString() {

            return "AddCartItemRequest[REDACTED]";
        }
    }

    public record UpdateCartQuantityRequest(

            @NotNull
            @Min(1)
            @Max(100)
            Integer quantity) {

        @Override
        public String toString() {

            return "UpdateCartQuantityRequest[REDACTED]";
        }
    }
}