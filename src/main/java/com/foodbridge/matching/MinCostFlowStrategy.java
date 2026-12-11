package com.foodbridge.matching;

import java.util.ArrayList;
import java.util.List;

/**
 * Optimal strategy: models the whole city as a flow network and solves it with
 * {@link MinCostMaxFlow}.
 *
 * <pre>
 *            cap = meals            cap = min(meals, room)          cap = room
 *            cost = urgency         cost = distance                 cost = 0
 *   SOURCE ───────────────► LISTING ─────────────────────► RECIPIENT ───────────► SINK
 * </pre>
 *
 * <ul>
 *   <li><b>Max flow</b> = the most meals that can be delivered safely. This is the main goal,
 *       and it is guaranteed to be at least as good as any greedy order.</li>
 *   <li><b>Min cost</b> breaks ties: among all ways of saving that many meals, prefer food that
 *       expires sooner (urgency cost = minutes of shelf life left x weight) and shorter trips
 *       (distance cost per meal).</li>
 * </ul>
 * Costs are integers in units of 10 metres.
 */
public final class MinCostFlowStrategy implements MatchingStrategy {

    private static final double UNITS_PER_KM = 100.0;      // 1 unit = 10 m

    @Override
    public StrategyType type() {
        return StrategyType.MIN_COST_FLOW;
    }

    @Override
    public List<Assignment> solve(MatchingProblem problem) {
        List<ListingNode> listings = problem.listings();
        List<RecipientNode> recipients = problem.recipients();
        int l = listings.size();
        int r = recipients.size();
        int source = 0;
        int sink = l + r + 1;
        MinCostMaxFlow network = new MinCostMaxFlow(l + r + 2);

        double urgencyUnitsPerMinute = problem.rules().urgencyMetersPerMinute() / 10.0;
        List<MinCostMaxFlow.EdgeRef> routeEdges = new ArrayList<>();
        List<Route> routes = new ArrayList<>();
        boolean[] recipientUsed = new boolean[r];

        for (int i = 0; i < l; i++) {
            List<Route> feasible = problem.routesFor(i);
            if (feasible.isEmpty()) {
                continue;                                   // nobody can receive it in time
            }
            ListingNode listing = listings.get(i);
            long urgencyCost = Math.round(problem.minutesToExpiry(i) * urgencyUnitsPerMinute);
            network.addEdge(source, 1 + i, listing.meals(), urgencyCost);
            for (Route route : feasible) {
                int room = recipients.get(route.recipientIndex()).capacity();
                long distanceCost = Math.round(route.distanceKm() * UNITS_PER_KM);
                routeEdges.add(network.addEdge(1 + i, 1 + l + route.recipientIndex(),
                        Math.min(listing.meals(), room), distanceCost));
                routes.add(route);
                recipientUsed[route.recipientIndex()] = true;
            }
        }
        for (int j = 0; j < r; j++) {
            if (recipientUsed[j]) {
                network.addEdge(1 + l + j, sink, recipients.get(j).capacity(), 0);
            }
        }

        network.solve(source, sink);

        List<Assignment> out = new ArrayList<>();
        for (int k = 0; k < routes.size(); k++) {
            int flow = network.flowOn(routeEdges.get(k));
            if (flow > 0) {
                Route route = routes.get(k);
                out.add(new Assignment(
                        listings.get(route.listingIndex()).id(),
                        recipients.get(route.recipientIndex()).id(),
                        flow, route.distanceKm(), route.etaMinutes()));
            }
        }
        return out;
    }
}
