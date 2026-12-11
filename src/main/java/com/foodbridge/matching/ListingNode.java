package com.foodbridge.matching;

import com.foodbridge.domain.DietType;

import java.time.Instant;

/** A batch of food waiting to be placed, as seen by the matching engine. */
public record ListingNode(
        long id,
        double latitude,
        double longitude,
        DietType dietType,
        boolean requiresRefrigeration,
        int meals,
        Instant expiresAt) {

    public ListingNode {
        if (meals <= 0) {
            throw new IllegalArgumentException("meals must be positive");
        }
    }
}
