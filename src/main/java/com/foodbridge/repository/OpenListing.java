package com.foodbridge.repository;

import com.foodbridge.domain.DietType;

import java.time.Instant;

/** A listing that still has meals to give, with its pickup location (the donor's address). */
public record OpenListing(
        long id,
        String title,
        String donorName,
        double latitude,
        double longitude,
        DietType dietType,
        boolean requiresRefrigeration,
        int remainingMeals,
        Instant expiresAt,
        int version) {
}
