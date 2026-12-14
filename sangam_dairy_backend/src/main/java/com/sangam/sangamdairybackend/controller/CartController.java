package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.CartItem;
import com.sangam.sangamdairybackend.repository.CartItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/cart")
@CrossOrigin(origins = "*")
@SuppressWarnings("all")
public class CartController {

    private final CartItemRepository cartItemRepository;

    public CartController(CartItemRepository cartItemRepository) {
        this.cartItemRepository = cartItemRepository;
    }

    // ============================================================
    // GET CART
    // ============================================================

    @GetMapping("/{cartKey}")
    public List<CartItem> getCart(
            @PathVariable String cartKey) {

        return cartItemRepository.findByCartKey(cartKey);
    }

    // ============================================================
    // ADD TO CART
    // ============================================================

    @PostMapping
    public CartItem addToCart(
            @RequestBody CartItem cartItem) {

        var existingItem =
                cartItemRepository
                        .findByCartKeyAndProductIdAndPackSize(
                                cartItem.getCartKey(),
                                cartItem.getProductId(),
                                cartItem.getPackSize()
                        );

        if (existingItem.isPresent()) {

            CartItem item = existingItem.get();

            int oldQuantity =
                    item.getQuantity() == null
                            ? 0
                            : item.getQuantity();

            int newQuantity =
                    cartItem.getQuantity() == null
                            ? 1
                            : cartItem.getQuantity();

            item.setQuantity(oldQuantity + newQuantity);

            return cartItemRepository.save(item);
        }

        return cartItemRepository.save(cartItem);
    }

    // ============================================================
    // UPDATE QUANTITY
    // ============================================================

    @PutMapping("/{id}")
    public CartItem updateQuantity(
            @PathVariable Long id,
            @RequestParam(required = false) String cartKey,
            @RequestBody CartItem cartItem) {

        CartItem existingItem = findOwnedItem(id, cartKey);

        Integer quantity = cartItem.getQuantity();
        if (quantity == null || quantity < 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Quantity must be at least 1."
            );
        }

        existingItem.setQuantity(quantity);

        return cartItemRepository.save(existingItem);
    }

    // ============================================================
    // REMOVE ITEM
    // ============================================================

    @DeleteMapping("/{id}")
    public void removeFromCart(
            @PathVariable Long id,
            @RequestParam(required = false) String cartKey) {

        cartItemRepository.delete(findOwnedItem(id, cartKey));
    }

    // ============================================================
    // CLEAR CART
    // ============================================================

    // Derived delete queries need a transaction, or Spring Data refuses
    // to run them.
    @Transactional
    @DeleteMapping("/clear/{cartKey}")
    public void clearCart(
            @PathVariable String cartKey) {

        cartItemRepository.deleteByCartKey(cartKey);
    }

    // ============================================================
    // FIND AN ITEM THAT BELONGS TO THE CALLER'S CART
    // ============================================================

    // When the app sends its cartKey, an item from another customer's cart
    // is treated as not found, so nobody can change someone else's cart.
    private CartItem findOwnedItem(Long id, String cartKey) {
        CartItem item = cartItemRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Cart item not found with id: " + id
                ));

        if (cartKey != null && !cartKey.equals(item.getCartKey())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Cart item not found with id: " + id
            );
        }

        return item;
    }
}
