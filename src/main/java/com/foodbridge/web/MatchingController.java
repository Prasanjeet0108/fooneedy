package com.foodbridge.web;

import com.foodbridge.matching.StrategyType;
import com.foodbridge.service.MatchingRunSummary;
import com.foodbridge.service.MatchingService;
import com.foodbridge.service.SimulationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matching")
public class MatchingController {

    private final MatchingService matching;
    private final SimulationService simulation;

    public MatchingController(MatchingService matching, SimulationService simulation) {
        this.matching = matching;
        this.simulation = simulation;
    }

    /** Run the engine now against live data (it also runs on a schedule in production). */
    @PostMapping("/run")
    public MatchingRunSummary run(@RequestParam(required = false) StrategyType strategy) {
        return matching.run(strategy);
    }

    /** Compare all strategies on a reproducible synthetic city. Read-only: nothing is saved. */
    @GetMapping("/simulate")
    public SimulationService.SimulationReport simulate(
            @RequestParam(defaultValue = "80") @Min(1) @Max(1000) int listings,
            @RequestParam(defaultValue = "40") @Min(1) @Max(300) int recipients,
            @RequestParam(defaultValue = "1") long seed) {
        return simulation.simulate(listings, recipients, seed);
    }
}
