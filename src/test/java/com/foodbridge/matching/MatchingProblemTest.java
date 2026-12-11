package com.foodbridge.matching;

import com.foodbridge.domain.DietType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MatchingProblemTest {

    private static final Instant NOW = Instant.parse("2026-01-15T12:00:00Z");
    private static final double LAT = 12.9716;
    private static final double LON = 77.5946;
    private static final MatchingRules RULES = MatchingRules.defaults();  // 20 km/h, 15 min handling, 30 min margin, 15 km

    private static ListingNode listing(DietType diet, boolean cold, int minutesLeft) {
        return new ListingNode(1, LAT, LON, diet, cold, 10, NOW.plus(Duration.ofMinutes(minutesLeft)));
    }

    private static RecipientNode recipient(double kmNorth, boolean veg, boolean nonVeg, boolean fridge) {
        return new RecipientNode(1, LAT + kmNorth / 110.574, LON, veg, nonVeg, fridge, 50);
    }

    private static int routes(ListingNode l, RecipientNode r) {
        return MatchingProblem.of(List.of(l), List.of(r), RULES, NOW).routeCount();
    }

    @Test
    void compatibleNearbyRecipientIsFeasible() {
        assertThat(routes(listing(DietType.VEG, false, 240), recipient(2, true, true, false))).isEqualTo(1);
    }

    @Test
    void dietMustMatch() {
        assertThat(routes(listing(DietType.NON_VEG, false, 240), recipient(2, true, false, false))).isZero();
    }

    @Test
    void coldFoodNeedsRefrigeration() {
        assertThat(routes(listing(DietType.VEG, true, 240), recipient(2, true, true, false))).isZero();
        assertThat(routes(listing(DietType.VEG, true, 240), recipient(2, true, true, true))).isEqualTo(1);
    }

    @Test
    void recipientsBeyondRadiusAreExcluded() {
        assertThat(routes(listing(DietType.VEG, false, 600), recipient(16, true, true, false))).isZero();
    }

    @Test
    void foodMustArriveBeforeTheSafetyMargin() {
        // 5 km at 20 km/h = 15 min + 15 min handling = 30 min ETA; plus 30 min margin = 60 min needed.
        assertThat(routes(listing(DietType.VEG, false, 59), recipient(5, true, true, false))).isZero();
        assertThat(routes(listing(DietType.VEG, false, 61), recipient(5, true, true, false))).isEqualTo(1);
    }

    @Test
    void routesAreSortedNearestFirst() {
        ListingNode l = listing(DietType.VEG, false, 240);
        RecipientNode far = new RecipientNode(1, LAT + 6 / 110.574, LON, true, true, false, 10);
        RecipientNode near = new RecipientNode(2, LAT + 1 / 110.574, LON, true, true, false, 10);
        MatchingProblem p = MatchingProblem.of(List.of(l), List.of(far, near), RULES, NOW);
        assertThat(p.routesFor(0)).extracting(Route::recipientIndex).containsExactly(1, 0);
    }
}
