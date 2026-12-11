package com.foodbridge.service;

import com.foodbridge.matching.StrategyType;

/** Result of one run of the matching engine against the live database. */
public record MatchingRunSummary(
        Status status,
        String message,
        Long runId,
        StrategyType strategy,
        int listingsExpired,
        int listingsConsidered,
        int recipientsConsidered,
        int feasibleRoutes,
        int mealsAvailable,
        int mealsAllocated,
        double rescueRatePct,
        double kmPerMeal,
        int allocationsCreated,
        long solverMicros) {

    public enum Status {
        COMPLETED,
        NOTHING_TO_MATCH,
        SKIPPED_LOCKED,
        CONFLICT_RETRY_LATER
    }

    static MatchingRunSummary notRun(Status status, String message, StrategyType strategy, int expired,
                                     int listings, int recipients) {
        return new MatchingRunSummary(status, message, null, strategy, expired, listings, recipients,
                0, 0, 0, 0, 0, 0, 0);
    }
}
