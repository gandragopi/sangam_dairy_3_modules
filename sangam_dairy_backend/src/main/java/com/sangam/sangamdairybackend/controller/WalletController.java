package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.WalletTransaction;
import com.sangam.sangamdairybackend.service.CustomerWalletService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final CustomerWalletService walletService;

    public WalletController(
            CustomerWalletService walletService) {

        this.walletService = walletService;
    }

    @GetMapping
    public ResponseEntity<List<WalletTransaction>> getTransactions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String customerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(walletService.getTransactions(
                        jwt,
                        customerKey
                ));
    }

    @GetMapping("/{customerKey}")
    public ResponseEntity<List<WalletTransaction>> getTransactionsByKey(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String customerKey) {

        return getTransactions(jwt, customerKey);
    }
}