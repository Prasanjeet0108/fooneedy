package com.foodbridge.domain;

import java.time.OffsetDateTime;

public record FoodListing(
        long id,
        long donorId,
        String donorName,
        String title,
        DietType dietType,
        int quantityMeals,
        int remainingMeals,
        boolean requiresRefrigeration,
        OffsetDateTime preparedAt,
        OffsetDateTime expiresAt,
        String photoKey,
        ListingStatus status,
        int version,
        OffsetDateTime createdAt) {
}
