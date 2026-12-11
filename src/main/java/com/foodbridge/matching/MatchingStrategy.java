package com.foodbridge.matching;

import java.util.List;

/** An algorithm that decides which recipient gets how many meals of which listing. */
public interface MatchingStrategy {

    StrategyType type();

    /** Produce assignments. Must respect recipient capacity, listing size and route feasibility. */
    List<Assignment> solve(MatchingProblem problem);

    /** Solve and measure. */
    default MatchingResult run(MatchingProblem problem) {
        long start = System.nanoTime();
        List<Assignment> assignments = solve(problem);
        long micros = (System.nanoTime() - start) / 1_000;
        return MatchingResult.of(type(), assignments, problem.totalMeals(), micros);
    }
}
