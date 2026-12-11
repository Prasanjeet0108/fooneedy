package com.foodbridge.matching;

import java.util.List;

/** What a strategy decided, plus the numbers used to compare strategies. */
public record MatchingResult(
        StrategyType strategy,
        List<Assignment> assignments,
        int mealsAvailable,
        int mealsAllocated,
        double totalMealKm,
        long durationMicros) {

    public static MatchingResult of(StrategyType strategy, List<Assignment> assignments,
                                    int mealsAvailable, long durationMicros) {
        int allocated = 0;
        double mealKm = 0;
        for (Assignment a : assignments) {
            allocated += a.meals();
            mealKm += a.meals() * a.distanceKm();
        }
        return new MatchingResult(strategy, List.copyOf(assignments), mealsAvailable, allocated, mealKm, durationMicros);
    }

    /** Share of the available meals that were placed, 0..1. */
    public double rescueRate() {
        return mealsAvailable == 0 ? 0.0 : (double) mealsAllocated / mealsAvailable;
    }

    /** Average distance travelled per allocated meal. */
    public double kmPerMeal() {
        return mealsAllocated == 0 ? 0.0 : totalMealKm / mealsAllocated;
    }
}
