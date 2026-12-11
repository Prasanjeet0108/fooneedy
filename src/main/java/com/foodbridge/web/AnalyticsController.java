package com.foodbridge.web;

import com.foodbridge.repository.AnalyticsRepository.DailyRescue;
import com.foodbridge.repository.AnalyticsRepository.DonorRank;
import com.foodbridge.repository.AnalyticsRepository.RecipientLoad;
import com.foodbridge.repository.AnalyticsRepository.StrategyStats;
import com.foodbridge.repository.AnalyticsRepository.WasteByHour;
import com.foodbridge.service.AnalyticsService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/impact")
    public AnalyticsService.Impact impact() {
        return analytics.impact();
    }

    @GetMapping("/leaderboard")
    public List<DonorRank> leaderboard(@RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit) {
        return analytics.leaderboard(limit);
    }

    @GetMapping("/daily")
    public List<DailyRescue> daily(@RequestParam(defaultValue = "30") @Min(1) @Max(366) int days) {
        return analytics.daily(days);
    }

    @GetMapping("/recipient-load")
    public List<RecipientLoad> recipientLoad() {
        return analytics.recipientLoadToday();
    }

    @GetMapping("/waste-by-hour")
    public List<WasteByHour> wasteByHour() {
        return analytics.wasteByHour();
    }

    @GetMapping("/strategies")
    public List<StrategyStats> strategies() {
        return analytics.strategies();
    }
}
