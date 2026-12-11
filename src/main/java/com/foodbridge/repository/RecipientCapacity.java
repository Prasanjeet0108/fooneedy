package com.foodbridge.repository;

/** A recipient with how many more meals it can accept today. */
public record RecipientCapacity(
        long id,
        String name,
        double latitude,
        double longitude,
        boolean acceptsVeg,
        boolean acceptsNonVeg,
        boolean hasRefrigeration,
        int remainingCapacity) {
}
