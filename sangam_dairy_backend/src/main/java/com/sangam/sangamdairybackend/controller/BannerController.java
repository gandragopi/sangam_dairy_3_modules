package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Banner;
import com.sangam.sangamdairybackend.repository.BannerRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/banners")
@SuppressWarnings("all")
public class BannerController {

    private final BannerRepository bannerRepository;

    public BannerController(BannerRepository bannerRepository) {
        this.bannerRepository = bannerRepository;
    }

    @GetMapping
    public List<Banner> getAllBanners() {
        return bannerRepository.findAll()
                .stream()
                .filter(item -> Boolean.TRUE.equals(item.getActive()))
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Banner> getBannerById(@PathVariable String id) {
        return bannerRepository.findById(id)
                .filter(item -> Boolean.TRUE.equals(item.getActive()))
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public Banner createBanner(@RequestBody Banner banner) {
        if (banner.getId() == null || banner.getId().trim().isEmpty()) {
            banner.setId("BAN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        }
        if (banner.getActive() == null) {
            banner.setActive(true);
        }
        return bannerRepository.save(banner);
    }
    @PutMapping("/{id}")
    public ResponseEntity<Banner> updateBanner(
            @PathVariable String id,
            @RequestBody Banner updatedBanner) {

        return bannerRepository.findById(id)
                .filter(item -> Boolean.TRUE.equals(item.getActive()))
                .map(existingBanner -> {
                    existingBanner.setTitle(updatedBanner.getTitle());
                    existingBanner.setSubtitle(updatedBanner.getSubtitle());
                    existingBanner.setTag(updatedBanner.getTag());
                    existingBanner.setImageUrl(updatedBanner.getImageUrl());

                    if (updatedBanner.getActive() != null) {
                        existingBanner.setActive(updatedBanner.getActive());
                    }

                    Banner savedBanner = bannerRepository.save(existingBanner);

                    return ResponseEntity.ok(savedBanner);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBanner(@PathVariable String id) {
        if (bannerRepository.existsById(id)) {
            bannerRepository.deleteById(id);
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.notFound().build();
    }
}
