package com.foodbridge.matching;

import com.foodbridge.domain.DietType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Small hand-built cities that show how the two strategies differ. */
class StrategyBehaviourTest {

    private static final Instant NOW = Instant.parse("2026-01-15T18:00:00Z");
    private static final double LAT = 12.9716;
    private static final double LON = 77.5946;
    private static final double KM = 1 / 110.574;               // one km of latitude

    private final GreedyEdfStrategy greedy = new GreedyEdfStrategy();
    private final MinCostFlowStrategy optimal = new MinCostFlowStrategy();

    private static Instant in(int minutes) {
        return NOW.plus(Duration.ofMinutes(minutes));
    }

    /**
     * The "greedy trap":
     * A (urgent, warm) can go to R1 or R2 but R1 is nearer.
     * B (later, needs a fridge) can only go to R1, the only recipient with a fridge.
     * Greedy serves A first and gives it R1, so B's food is wasted. Min-cost flow sends A to R2.
     */
    private MatchingProblem greedyTrap() {
        ListingNode a = new ListingNode(1, LAT, LON, DietType.VEG, false, 10, in(120));
        ListingNode b = new ListingNode(2, LAT + 1 * KM, LON, DietType.VEG, true, 10, in(300));
        RecipientNode r1 = new RecipientNode(101, LAT + 1 * KM, LON, true, true, true, 10);
        RecipientNode r2 = new RecipientNode(102, LAT - 2 * KM, LON, true, true, false, 10);
        return MatchingProblem.of(List.of(a, b), List.of(r1, r2), MatchingRules.defaults(), NOW);
    }

    @Test
    void greedyFallsIntoTheTrap() {
        MatchingResult result = greedy.run(greedyTrap());
        assertThat(result.mealsAllocated()).isEqualTo(10);
        assertThat(result.assignments()).singleElement()
                .satisfies(x -> assertThat(x.recipientId()).isEqualTo(101));
    }

    @Test
    void minCostFlowSavesEveryMeal() {
        MatchingResult result = optimal.run(greedyTrap());
        assertThat(result.mealsAllocated()).isEqualTo(20);
        assertThat(result.assignments())
                .extracting(Assignment::listingId, Assignment::recipientId)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(1L, 102L),
                        org.assertj.core.groups.Tuple.tuple(2L, 101L));
    }

    @Test
    void whenCapacityIsScarceTheFoodThatExpiresFirstWins() {
        ListingNode soon = new ListingNode(1, LAT, LON, DietType.VEG, false, 10, in(90));
        ListingNode later = new ListingNode(2, LAT, LON, DietType.VEG, false, 10, in(400));
        RecipientNode only = new RecipientNode(101, LAT + 1 * KM, LON, true, true, false, 10);
        MatchingProblem p = MatchingProblem.of(List.of(later, soon), List.of(only), MatchingRules.defaults(), NOW);

        MatchingResult result = optimal.run(p);

        assertThat(result.mealsAllocated()).isEqualTo(10);
        assertThat(result.assignments()).singleElement()
                .satisfies(x -> assertThat(x.listingId()).isEqualTo(1L));
    }

    @Test
    void prefersTheNearerRecipientWhenBothHaveRoom() {
        ListingNode food = new ListingNode(1, LAT, LON, DietType.VEG, false, 10, in(300));
        RecipientNode far = new RecipientNode(101, LAT + 8 * KM, LON, true, true, false, 10);
        RecipientNode near = new RecipientNode(102, LAT + 1 * KM, LON, true, true, false, 10);
        MatchingProblem p = MatchingProblem.of(List.of(food), List.of(far, near), MatchingRules.defaults(), NOW);

        assertThat(optimal.run(p).assignments()).singleElement()
                .satisfies(x -> assertThat(x.recipientId()).isEqualTo(102L));
    }

    @Test
    void splitsALargeBatchAcrossRecipients() {
        ListingNode wedding = new ListingNode(1, LAT, LON, DietType.VEG, false, 120, in(300));
        RecipientNode r1 = new RecipientNode(101, LAT + 1 * KM, LON, true, true, false, 50);
        RecipientNode r2 = new RecipientNode(102, LAT + 2 * KM, LON, true, true, false, 50);
        MatchingProblem p = MatchingProblem.of(List.of(wedding), List.of(r1, r2), MatchingRules.defaults(), NOW);

        for (MatchingStrategy strategy : List.of(greedy, optimal)) {
            MatchingResult result = strategy.run(p);
            assertThat(result.mealsAllocated()).as(strategy.type().name()).isEqualTo(100);
            assertThat(result.assignments()).as(strategy.type().name()).hasSize(2);
        }
    }

    @Test
    void emptyProblemProducesNoAssignments() {
        MatchingProblem p = MatchingProblem.of(List.of(), List.of(), MatchingRules.defaults(), NOW);
        assertThat(greedy.run(p).assignments()).isEmpty();
        assertThat(optimal.run(p).assignments()).isEmpty();
        assertThat(optimal.run(p).rescueRate()).isZero();
    }
}
