package com.foodbridge.service;

import com.foodbridge.matching.MatchingProblem;
import com.foodbridge.matching.MatchingResult;
import com.foodbridge.matching.RecipientNode;
import com.foodbridge.matching.ScenarioGenerator;
import com.foodbridge.matching.StrategyType;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs every strategy on the same synthetic city (no database involved) so anyone can see,
 * reproducibly, how much more food the optimal algorithm saves than the greedy baseline.
 */
@Service
public class SimulationService {

    public record StrategyReport(StrategyType strategy, int mealsAllocated, double rescueRatePct,
                                 double totalMealKm, double kmPerMeal, double runtimeMs) {
    }

    public record SimulationReport(int listings, int recipients, long seed, int feasibleRoutes,
                                   int mealsAvailable, int totalRecipientCapacity, List<StrategyReport> strategies,
                                   int extraMealsSavedByOptimal, double travelKmSavedByOptimal) {
    }

    private final MatchingService matching;
    private final Clock clock;

    public SimulationService(MatchingService matching, Clock clock) {
        this.matching = matching;
        this.clock = clock;
    }

    public SimulationReport simulate(int listingCount, int recipientCount, long seed) {
        ScenarioGenerator.Scenario scenario = ScenarioGenerator.generate(listingCount, recipientCount, seed,
                clock.instant());
        MatchingProblem problem = MatchingProblem.of(scenario.listings(), scenario.recipients(),
                matching.rules(), scenario.now());

        List<StrategyReport> reports = new ArrayList<>();
        MatchingResult greedy = null;
        MatchingResult optimal = null;
        for (StrategyType type : StrategyType.values()) {
            MatchingResult result = matching.strategy(type).run(problem);
            reports.add(new StrategyReport(type, result.mealsAllocated(),
                    MatchingService.round(result.rescueRate() * 100, 1),
                    MatchingService.round(result.totalMealKm(), 1),
                    MatchingService.round(result.kmPerMeal(), 3),
                    result.durationMicros() / 1000.0));
            if (type == StrategyType.GREEDY_EDF) {
                greedy = result;
            } else if (type == StrategyType.MIN_COST_FLOW) {
                optimal = result;
            }
        }
        int capacity = scenario.recipients().stream().mapToInt(RecipientNode::capacity).sum();
        return new SimulationReport(listingCount, recipientCount, seed, problem.routeCount(), problem.totalMeals(),
                capacity, reports, optimal.mealsAllocated() - greedy.mealsAllocated(),
                MatchingService.round(greedy.totalMealKm() - optimal.totalMealKm(), 1));
    }
}
