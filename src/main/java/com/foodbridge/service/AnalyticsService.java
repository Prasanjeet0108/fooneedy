package com.foodbridge.service;

import com.foodbridge.config.FoodBridgeProperties;
import com.foodbridge.repository.AnalyticsRepository;
import com.foodbridge.repository.AnalyticsRepository.DailyRescue;
import com.foodbridge.repository.AnalyticsRepository.DonorRank;
import com.foodbridge.repository.AnalyticsRepository.ImpactTotals;
import com.foodbridge.repository.AnalyticsRepository.RecipientLoad;
import com.foodbridge.repository.AnalyticsRepository.StrategyStats;
import com.foodbridge.repository.AnalyticsRepository.WasteByHour;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class AnalyticsService {

    public record Impact(ImpactTotals totals, double rescueRatePct, double foodSavedKg, double co2eAvoidedKg,
                         String assumptions) {
    }

    private final AnalyticsRepository analytics;
    private final FoodBridgeProperties props;
    private final Clock clock;

    public AnalyticsService(AnalyticsRepository analytics, FoodBridgeProperties props, Clock clock) {
        this.analytics = analytics;
        this.props = props;
        this.clock = clock;
    }

    public Impact impact() {
        ImpactTotals totals = analytics.impactTotals();
        long decided = totals.mealsRescued() + totals.mealsWasted();
        double rate = decided == 0 ? 0 : 100.0 * totals.mealsRescued() / decided;
        double kg = totals.mealsRescued() * props.impact().kgFoodPerMeal();
        double co2 = kg * props.impact().kgCo2ePerKgFood();
        String assumptions = "%.2f kg food per meal, %.2f kg CO2e avoided per kg of food not wasted"
                .formatted(props.impact().kgFoodPerMeal(), props.impact().kgCo2ePerKgFood());
        return new Impact(totals, MatchingService.round(rate, 1), MatchingService.round(kg, 1),
                MatchingService.round(co2, 1), assumptions);
    }

    public List<DonorRank> leaderboard(int limit) {
        return analytics.donorLeaderboard(limit);
    }

    public List<DailyRescue> daily(int days) {
        Instant since = clock.instant().atZone(props.zone()).toLocalDate()
                .minusDays(days - 1L).atStartOfDay(props.zone()).toInstant();
        return analytics.dailyRescues(since, props.zone().getId());
    }

    public List<RecipientLoad> recipientLoadToday() {
        Instant dayStart = clock.instant().atZone(props.zone()).toLocalDate().atStartOfDay(props.zone()).toInstant();
        return analytics.recipientLoad(dayStart);
    }

    public List<WasteByHour> wasteByHour() {
        return analytics.wasteByHour(props.zone().getId());
    }

    public List<StrategyStats> strategies() {
        return analytics.strategyComparison();
    }
}
