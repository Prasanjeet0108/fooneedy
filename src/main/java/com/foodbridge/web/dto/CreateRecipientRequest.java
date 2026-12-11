package com.foodbridge.web.dto;

import com.foodbridge.domain.OrgType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateRecipientRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull OrgType orgType,
        @NotBlank @Email @Size(max = 160) String email,
        @Size(max = 20) String phone,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @NotNull @Min(1) @Max(100_000) Integer dailyCapacity,
        Boolean acceptsVeg,
        Boolean acceptsNonVeg,
        Boolean hasRefrigeration) {

    public boolean acceptsVegOrDefault() {
        return acceptsVeg == null || acceptsVeg;
    }

    public boolean acceptsNonVegOrDefault() {
        return acceptsNonVeg == null || acceptsNonVeg;
    }

    public boolean hasRefrigerationOrDefault() {
        return hasRefrigeration != null && hasRefrigeration;
    }
}
