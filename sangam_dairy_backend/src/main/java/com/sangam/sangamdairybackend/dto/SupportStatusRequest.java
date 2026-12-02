package com.sangam.sangamdairybackend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SupportStatusRequest(
        @NotBlank
        String status,

        @NotNull
        @Positive
        Long updatedByAdminId
) {
}