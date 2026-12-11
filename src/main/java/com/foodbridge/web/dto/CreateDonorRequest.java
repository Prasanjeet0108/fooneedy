package com.foodbridge.web.dto;

import com.foodbridge.domain.DonorType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateDonorRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull DonorType donorType,
        @NotBlank @Email @Size(max = 160) String email,
        @Size(max = 20) String phone,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {
}
