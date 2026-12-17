package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.service.CustomerReferralService;
import com.sangam.sangamdairybackend.service.CustomerReferralService.ReferralResponse;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/referrals", "/api/referral"})
public class ReferralController {

    private final CustomerReferralService referralService;

    public ReferralController(
            CustomerReferralService referralService) {

        this.referralService = referralService;
    }

    @GetMapping
    public ResponseEntity<List<ReferralResponse>> getReferrals(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String referrerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(referralService.getReferrals(
                        jwt,
                        referrerKey
                ));
    }

    @GetMapping("/{referrerKey}")
    public ResponseEntity<List<ReferralResponse>> getReferralsByKey(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String referrerKey) {

        return getReferrals(jwt, referrerKey);
    }
}