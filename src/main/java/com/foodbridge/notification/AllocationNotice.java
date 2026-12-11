package com.foodbridge.notification;

import java.time.Instant;

/** Everything a recipient needs to go and collect food. */
public record AllocationNotice(
        long allocationId,
        long recipientId,
        String recipientName,
        long listingId,
        String listingTitle,
        String donorName,
        double pickupLatitude,
        double pickupLongitude,
        int meals,
        int etaMinutes,
        Instant expiresAt) {

    public String subject() {
        return "FoodBridge: " + meals + " meals allocated to " + recipientName;
    }

    public String body() {
        return """
                Hello %s,

                %d meals of "%s" from %s have been allocated to you.
                Pickup location: https://maps.google.com/?q=%.6f,%.6f
                Estimated door-to-door time: %d minutes
                Food is safe until: %s (UTC)

                Allocation #%d. Please mark it as picked up in FoodBridge once collected.
                """.formatted(recipientName, meals, listingTitle, donorName,
                pickupLatitude, pickupLongitude, etaMinutes, expiresAt, allocationId);
    }
}
