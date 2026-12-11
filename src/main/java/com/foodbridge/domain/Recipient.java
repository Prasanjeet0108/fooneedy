package com.foodbridge.domain;

import java.time.OffsetDateTime;

public record Recipient(
        long id,
        String name,
        OrgType orgType,
        String email,
        String phone,
        double latitude,
        double longitude,
        int dailyCapacity,
        boolean acceptsVeg,
        boolean acceptsNonVeg,
        boolean hasRefrigeration,
        boolean active,
        OffsetDateTime createdAt) {
}
