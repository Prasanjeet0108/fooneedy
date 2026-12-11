package com.foodbridge.matching;

/**
 * Tunable rules for deciding whether food can safely reach a recipient.
 *
 * @param averageSpeedKmph       average courier speed in city traffic
 * @param handlingMinutes        fixed time for pickup, packing and hand-over
 * @param safetyMarginMinutes    food must arrive at least this long before it expires
 * @param maxRadiusKm            never send food further than this
 * @param urgencyMetersPerMinute trade-off used by the min-cost-flow strategy: one minute of
 *                               remaining shelf life "costs" this many metres of travel, so
 *                               when capacity is scarce the food that expires first wins
 */
public record MatchingRules(
        double averageSpeedKmph,
        int handlingMinutes,
        int safetyMarginMinutes,
        double maxRadiusKm,
        double urgencyMetersPerMinute) {

    public MatchingRules {
        if (averageSpeedKmph <= 0) {
            throw new IllegalArgumentException("averageSpeedKmph must be positive");
        }
        if (handlingMinutes < 0 || safetyMarginMinutes < 0) {
            throw new IllegalArgumentException("minutes must not be negative");
        }
        if (maxRadiusKm <= 0) {
            throw new IllegalArgumentException("maxRadiusKm must be positive");
        }
        if (urgencyMetersPerMinute < 0) {
            throw new IllegalArgumentException("urgencyMetersPerMinute must not be negative");
        }
    }

    public static MatchingRules defaults() {
        return new MatchingRules(20.0, 15, 30, 15.0, 20.0);
    }

    /** Door-to-door minutes for a trip of {@code distanceKm}. */
    public int etaMinutes(double distanceKm) {
        return handlingMinutes + (int) Math.ceil(distanceKm / averageSpeedKmph * 60.0);
    }
}
