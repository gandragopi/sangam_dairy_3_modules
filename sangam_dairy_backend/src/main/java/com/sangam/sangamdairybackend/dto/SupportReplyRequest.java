package com.sangam.sangamdairybackend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SupportReplyRequest(

        @NotNull
        @Positive
        Long adminId,

        @NotBlank
        @Size(max = 5000)
        String message
) {
}
