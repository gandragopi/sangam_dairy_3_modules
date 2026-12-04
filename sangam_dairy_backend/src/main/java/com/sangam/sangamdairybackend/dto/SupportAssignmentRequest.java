package com.sangam.sangamdairybackend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SupportAssignmentRequest(
        @NotNull
        @Positive
        Long assignedAdminId,

        @NotNull
        @Positive
        Long assignedByAdminId
) {
}