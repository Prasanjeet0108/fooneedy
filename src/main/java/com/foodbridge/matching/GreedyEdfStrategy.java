package com.foodbridge.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Baseline strategy, the way a human dispatcher would do it:
 * take the batch that expires first (Earliest Deadline First) and send it to the nearest
 * recipient that still has room, then the next nearest, and so on.
 *
 * <p>Fast (O(L log L + routes)) and intuitive, but short-sighted: an early batch can use up
 * the only recipient a later batch could have reached. {@link MinCostFlowStrategy} fixes that.
 */
public final class GreedyEdfStrategy implements MatchingStrategy {

    @Override
    public StrategyType type() {
        return StrategyType.GREEDY_EDF;
    }

    @Override
    public List<Assignment> solve(MatchingProblem problem) {
        List<ListingNode> listings = problem.listings();
        int[] capacityLeft = problem.recipients().stream().mapToInt(RecipientNode::capacity).toArray();

        int[] order = IntStream.range(0, listings.size()).boxed()
                .sorted(Comparator.<Integer, java.time.Instant>comparing(i -> listings.get(i).expiresAt())
                        .thenComparing(i -> -listings.get(i).meals())
                        .thenComparingLong(i -> listings.get(i).id()))
                .mapToInt(Integer::intValue)
                .toArray();

        List<Assignment> out = new ArrayList<>();
        for (int i : order) {
            ListingNode listing = listings.get(i);
            int mealsLeft = listing.meals();
            for (Route route : problem.routesFor(i)) {            // nearest first
                if (mealsLeft == 0) {
                    break;
                }
                int room = capacityLeft[route.recipientIndex()];
                if (room == 0) {
                    continue;
                }
                int give = Math.min(mealsLeft, room);
                capacityLeft[route.recipientIndex()] -= give;
                mealsLeft -= give;
                RecipientNode recipient = problem.recipients().get(route.recipientIndex());
                out.add(new Assignment(listing.id(), recipient.id(), give, route.distanceKm(), route.etaMinutes()));
            }
        }
        return out;
    }
}
