package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Banner;
import com.sangam.sangamdairybackend.repository.BannerRepository;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/internal/banners")
public class InternalBannerController {

    private final BannerRepository bannerRepository;

    public InternalBannerController(BannerRepository bannerRepository) {
        this.bannerRepository = bannerRepository;
    }

    @GetMapping
    public ResponseEntity<List<Banner>> getAllBanners() {
        return ResponseEntity.ok(bannerRepository.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Banner> getBannerById(
            @PathVariable String id) {
        return bannerRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<Banner> createBanner(
            @RequestBody Banner banner) {

        if (banner.getId() == null || banner.getId().trim().isEmpty()) {
            banner.setId(
                "BAN-" + UUID.randomUUID()
                    .toString().substring(0, 8).toUpperCase()
            );
        }

        if (banner.getActive() == null) {
            banner.setActive(true);
        }

        return ResponseEntity.ok(bannerRepository.save(banner));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Banner> updateBanner(
            @PathVariable String id,
            @RequestBody Banner updatedBanner) {

        return bannerRepository.findById(id)
                .map(existingBanner -> {

                    existingBanner.setTitle(updatedBanner.getTitle());
                    existingBanner.setSubtitle(updatedBanner.getSubtitle());
                    existingBanner.setTag(updatedBanner.getTag());
                    existingBanner.setImageUrl(updatedBanner.getImageUrl());

                    if (updatedBanner.getActive() != null) {
                        existingBanner.setActive(updatedBanner.getActive());
                    }

                    return ResponseEntity.ok(
                        bannerRepository.save(existingBanner)
                    );
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBanner(
            @PathVariable String id) {

        if (!bannerRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }

        bannerRepository.deleteById(id);
        return ResponseEntity.ok().build();
    }
}