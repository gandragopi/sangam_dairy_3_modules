package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.InternalServiceSecurityConfig;
import com.sangam.sangamdairybackend.entity.Banner;
import com.sangam.sangamdairybackend.repository.BannerRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InternalBannerController.class)
@Import(InternalServiceSecurityConfig.class)
@TestPropertySource(properties = {
    "INTERNAL_SERVICE_JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
class InternalBannerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BannerRepository bannerRepository;

    private org.springframework.security.core.authority.SimpleGrantedAuthority authority(
            String scope) {
        return new org.springframework.security.core.authority.SimpleGrantedAuthority(
            "SCOPE_" + scope
        );
    }

    @Test
    void rejectsRequestWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/banners"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsGetAllBannersWithReadScope() throws Exception {
        when(bannerRepository.findAll()).thenReturn(List.of());

        mockMvc.perform(get("/api/internal/banners")
                .with(jwt().authorities(authority("banners:read"))))
            .andExpect(status().isOk());
    }

    @Test
    void allowsGetBannerByIdWithReadScope() throws Exception {
        Banner banner = new Banner();
        banner.setId("BAN-TEST123");
        banner.setTitle("Test Banner");

        when(bannerRepository.findById("BAN-TEST123"))
            .thenReturn(Optional.of(banner));

        mockMvc.perform(get("/api/internal/banners/BAN-TEST123")
                .with(jwt().authorities(authority("banners:read"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("BAN-TEST123"))
            .andExpect(jsonPath("$.title").value("Test Banner"));
    }

    @Test
    void returnsNotFoundForUnknownBanner() throws Exception {
        when(bannerRepository.findById("BAN-MISSING"))
            .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/internal/banners/BAN-MISSING")
                .with(jwt().authorities(authority("banners:read"))))
            .andExpect(status().isNotFound());
    }

    @Test
    void rejectsReadWithWrongScope() throws Exception {
        mockMvc.perform(get("/api/internal/banners")
                .with(jwt().authorities(authority("orders:read"))))
            .andExpect(status().isForbidden());
    }

    @Test
    void createsBannerWithWriteScope() throws Exception {
        when(bannerRepository.save(any(Banner.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/internal/banners")
                .with(jwt().authorities(authority("banners:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "title": "Test Banner",
                      "subtitle": "Test subtitle",
                      "tag": "Testing",
                      "imageUrl": "https://example.com/banner.jpg"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(org.hamcrest.Matchers.startsWith("BAN-")))
            .andExpect(jsonPath("$.active").value(true));

        verify(bannerRepository).save(any(Banner.class));
    }

    @Test
    void updatesBannerWithWriteScope() throws Exception {
        Banner existing = new Banner();
        existing.setId("BAN-TEST123");
        existing.setTitle("Old title");
        existing.setActive(true);

        when(bannerRepository.findById("BAN-TEST123"))
            .thenReturn(Optional.of(existing));
        when(bannerRepository.save(any(Banner.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(put("/api/internal/banners/BAN-TEST123")
                .with(jwt().authorities(authority("banners:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "title": "Updated title",
                      "subtitle": "Updated subtitle",
                      "tag": "Offer",
                      "imageUrl": "https://example.com/updated.jpg",
                      "active": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Updated title"));

        verify(bannerRepository).save(any(Banner.class));
    }

    @Test
    void deletesBannerWithWriteScope() throws Exception {
        when(bannerRepository.existsById("BAN-TEST123")).thenReturn(true);

        mockMvc.perform(delete("/api/internal/banners/BAN-TEST123")
                .with(jwt().authorities(authority("banners:write"))))
            .andExpect(status().isOk());

        verify(bannerRepository).deleteById("BAN-TEST123");
    }

    @Test
    void rejectsDeleteWithReadOnlyScope() throws Exception {
        mockMvc.perform(delete("/api/internal/banners/BAN-TEST123")
                .with(jwt().authorities(authority("banners:read"))))
            .andExpect(status().isForbidden());

        verify(bannerRepository, never()).deleteById(anyString());
    }
}