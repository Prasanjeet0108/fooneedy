package com.foodbridge.matching;

/** A feasible delivery: listing (by index) can safely reach recipient (by index). */
public record Route(int listingIndex, int recipientIndex, double distanceKm, int etaMinutes) {
}
