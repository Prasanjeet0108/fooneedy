package com.foodbridge.matching;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property-based checks on hundreds of random cities:
 * <ul>
 *   <li>both strategies only produce valid plans (capacity, batch size, feasibility),</li>
 *   <li>min-cost flow never saves fewer meals than greedy,</li>
 *   <li>min-cost flow saves exactly the theoretical maximum, verified against an
 *       independent max-flow implementation (Edmonds-Karp) written only for this test.</li>
 * </ul>
 */
class StrategyPropertyTest {

    private static final Instant NOW = Instant.parse("2026-01-15T18:00:00Z");

    private final GreedyEdfStrategy greedy = new GreedyEdfStrategy();
    private final MinCostFlowStrategy optimal = new MinCostFlowStrategy();

    @ParameterizedTest(name = "random cities, block {0}")
    @ValueSource(longs = {0, 1, 2, 3, 4})
    void plansAreValidAndOptimal(long block) {
        LongStream.range(block * 100, block * 100 + 100).forEach(seed -> {
            SplittableRandom random = new SplittableRandom(seed);
            int listings = random.nextInt(1, 25);
            int recipients = random.nextInt(1, 12);
            ScenarioGenerator.Scenario s = ScenarioGenerator.generate(listings, recipients, seed, NOW);
            MatchingProblem problem = MatchingProblem.of(s.listings(), s.recipients(), MatchingRules.defaults(), NOW);

            MatchingResult g = greedy.run(problem);
            MatchingResult o = optimal.run(problem);

            assertValid(problem, g, seed);
            assertValid(problem, o, seed);
            assertThat(o.mealsAllocated()).as("seed %d: optimal >= greedy", seed)
                    .isGreaterThanOrEqualTo(g.mealsAllocated());
            assertThat(o.mealsAllocated()).as("seed %d: optimal == max flow", seed)
                    .isEqualTo(edmondsKarpMaxMeals(problem));
        });
    }

    private static void assertValid(MatchingProblem problem, MatchingResult result, long seed) {
        Map<Long, Integer> perListing = new HashMap<>();
        Map<Long, Integer> perRecipient = new HashMap<>();
        Set<String> feasible = new HashSet<>();
        for (int i = 0; i < problem.listings().size(); i++) {
            for (Route r : problem.routesFor(i)) {
                feasible.add(problem.listings().get(i).id() + "->" + problem.recipients().get(r.recipientIndex()).id());
            }
        }
        for (Assignment a : result.assignments()) {
            assertThat(a.meals()).as("seed %d: positive meals", seed).isPositive();
            assertThat(feasible).as("seed %d: route must be feasible", seed)
                    .contains(a.listingId() + "->" + a.recipientId());
            perListing.merge(a.listingId(), a.meals(), Integer::sum);
            perRecipient.merge(a.recipientId(), a.meals(), Integer::sum);
        }
        for (ListingNode l : problem.listings()) {
            assertThat(perListing.getOrDefault(l.id(), 0)).as("seed %d: listing %d size", seed, l.id())
                    .isLessThanOrEqualTo(l.meals());
        }
        for (RecipientNode r : problem.recipients()) {
            assertThat(perRecipient.getOrDefault(r.id(), 0)).as("seed %d: recipient %d capacity", seed, r.id())
                    .isLessThanOrEqualTo(r.capacity());
        }
    }

    /** Independent oracle: plain Edmonds-Karp max flow on an adjacency matrix. */
    private static int edmondsKarpMaxMeals(MatchingProblem problem) {
        int l = problem.listings().size();
        int r = problem.recipients().size();
        int n = l + r + 2;
        int source = 0;
        int sink = n - 1;
        int[][] cap = new int[n][n];
        for (int i = 0; i < l; i++) {
            cap[source][1 + i] = problem.listings().get(i).meals();
            for (Route route : problem.routesFor(i)) {
                cap[1 + i][1 + l + route.recipientIndex()] = Integer.MAX_VALUE / 2;
            }
        }
        List<RecipientNode> recipients = problem.recipients();
        for (int j = 0; j < r; j++) {
            cap[1 + l + j][sink] = recipients.get(j).capacity();
        }
        int flow = 0;
        int[] parent = new int[n];
        while (true) {
            Arrays.fill(parent, -1);
            parent[source] = source;
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(source);
            while (!queue.isEmpty() && parent[sink] == -1) {
                int u = queue.poll();
                for (int v = 0; v < n; v++) {
                    if (parent[v] == -1 && cap[u][v] > 0) {
                        parent[v] = u;
                        queue.add(v);
                    }
                }
            }
            if (parent[sink] == -1) {
                return flow;
            }
            int push = Integer.MAX_VALUE;
            for (int v = sink; v != source; v = parent[v]) {
                push = Math.min(push, cap[parent[v]][v]);
            }
            for (int v = sink; v != source; v = parent[v]) {
                cap[parent[v]][v] -= push;
                cap[v][parent[v]] += push;
            }
            flow += push;
        }
    }
}
