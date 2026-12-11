package com.foodbridge.domain;

import java.time.OffsetDateTime;

public record Donor(
        long id,
        String name,
        DonorType donorType,
        String email,
        String phone,
        double latitude,
        double longitude,
        OffsetDateTime createdAt) {
}
