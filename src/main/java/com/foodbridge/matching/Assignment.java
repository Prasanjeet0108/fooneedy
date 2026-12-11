package com.foodbridge.matching;

/** Output of a strategy: send {@code meals} meals of a listing to a recipient. */
public record Assignment(long listingId, long recipientId, int meals, double distanceKm, int etaMinutes) {
}
