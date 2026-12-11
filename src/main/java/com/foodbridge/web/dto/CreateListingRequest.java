package com.foodbridge.web.dto;

import com.foodbridge.domain.DietType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/** Give either {@code shelfLifeMinutes} (from preparation) or an absolute {@code expiresAt}. */
public record CreateListingRequest(
        @NotNull Long donorId,
        @NotBlank @Size(max = 160) String title,
        @NotNull DietType dietType,
        @NotNull @Min(1) @Max(10_000) Integer quantityMeals,
        Boolean requiresRefrigeration,
        OffsetDateTime preparedAt,
        @Min(30) @Max(4_320) Integer shelfLifeMinutes,
        OffsetDateTime expiresAt) {
}
