package com.foodbridge.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Reporting queries: CTEs, window functions, views and conditional aggregation. */
@Repository
public class AnalyticsRepository {

    public record ImpactTotals(long listings, long activeDonors, long recipientsServed, long mealsPosted,
                               long mealsRescued, long mealsDelivered, long mealsWasted,
                               BigDecimal avgMinutesToFirstMatch) {
    }

    public record DonorRank(int rank, long donorId, String name, String donorType, long listings,
                            long mealsRescued, long mealsWasted, BigDecimal rescueRatePct) {
    }

    public record DailyRescue(LocalDate day, long meals, long recipients, long cumulativeMeals,
                              BigDecimal movingAvg7d) {
    }

    public record RecipientLoad(long recipientId, String name, String orgType, int dailyCapacity,
                                long mealsToday, BigDecimal utilizationPct) {
    }

    public record WasteByHour(int hourOfDay, long listings, long mealsWasted) {
    }

    public record StrategyStats(String strategy, long runs, long mealsAvailable, long mealsAllocated,
                                BigDecimal rescueRatePct, BigDecimal kmPerMeal, BigDecimal avgDurationMs) {
    }

    private final JdbcClient jdbc;

    public AnalyticsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public ImpactTotals impactTotals() {
        return jdbc.sql("""
                        SELECT COUNT(*)                               AS listings,
                               COUNT(DISTINCT o.donor_id)             AS active_donors,
                               (SELECT COUNT(DISTINCT a.recipient_id)
                                  FROM allocation a
                                 WHERE a.status <> 'CANCELLED')       AS recipients_served,
                               COALESCE(SUM(o.quantity_meals), 0)     AS meals_posted,
                               COALESCE(SUM(o.meals_allocated), 0)    AS meals_rescued,
                               COALESCE(SUM(o.meals_delivered), 0)    AS meals_delivered,
                               COALESCE(SUM(o.meals_wasted), 0)       AS meals_wasted,
                               ROUND(AVG((EXTRACT(EPOCH FROM o.first_allocated_at)
                                        - EXTRACT(EPOCH FROM o.created_at)) / 60.0), 1) AS avg_minutes_to_match
                        FROM v_listing_outcome o
                        """)
                .query((rs, n) -> new ImpactTotals(
                        rs.getLong("listings"),
                        rs.getLong("active_donors"),
                        rs.getLong("recipients_served"),
                        rs.getLong("meals_posted"),
                        rs.getLong("meals_rescued"),
                        rs.getLong("meals_delivered"),
                        rs.getLong("meals_wasted"),
                        rs.getBigDecimal("avg_minutes_to_match")))
                .single();
    }

    /** Donors ranked by meals rescued, with ties sharing a rank (RANK window function). */
    public List<DonorRank> donorLeaderboard(int limit) {
        return jdbc.sql("""
                        WITH donor_totals AS (
                            SELECT d.id, d.name, d.donor_type,
                                   COUNT(o.listing_id)                 AS listings,
                                   COALESCE(SUM(o.meals_allocated), 0) AS meals_rescued,
                                   COALESCE(SUM(o.meals_wasted), 0)    AS meals_wasted
                            FROM donor d
                            LEFT JOIN v_listing_outcome o ON o.donor_id = d.id
                            GROUP BY d.id, d.name, d.donor_type
                        )
                        SELECT RANK() OVER (ORDER BY meals_rescued DESC) AS leaderboard_rank,
                               id, name, donor_type, listings, meals_rescued, meals_wasted,
                               ROUND(100.0 * meals_rescued / NULLIF(meals_rescued + meals_wasted, 0), 1)
                                   AS rescue_rate_pct
                        FROM donor_totals
                        ORDER BY leaderboard_rank, name
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query((rs, n) -> new DonorRank(
                        rs.getInt("leaderboard_rank"),
                        rs.getLong("id"),
                        rs.getString("name"),
                        rs.getString("donor_type"),
                        rs.getLong("listings"),
                        rs.getLong("meals_rescued"),
                        rs.getLong("meals_wasted"),
                        rs.getBigDecimal("rescue_rate_pct")))
                .list();
    }

    /**
     * Meals rescued per local calendar day, with a running total and a 7-day moving average.
     * The CTE converts timestamps to the business time zone before grouping by day.
     */
    public List<DailyRescue> dailyRescues(Instant since, String zone) {
        return jdbc.sql("""
                        WITH local_allocations AS (
                            SELECT CAST((a.created_at AT TIME ZONE :zone) AS DATE) AS rescue_day,
                                   a.meals,
                                   a.recipient_id
                            FROM allocation a
                            WHERE a.status <> 'CANCELLED'
                              AND a.created_at >= :since
                        ),
                        per_day AS (
                            SELECT rescue_day,
                                   SUM(meals)                   AS meals,
                                   COUNT(DISTINCT recipient_id) AS recipients
                            FROM local_allocations
                            GROUP BY rescue_day
                        )
                        SELECT rescue_day, meals, recipients,
                               SUM(meals) OVER (ORDER BY rescue_day
                                                ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS cumulative_meals,
                               ROUND(AVG(meals) OVER (ORDER BY rescue_day
                                                      ROWS BETWEEN 6 PRECEDING AND CURRENT ROW), 1) AS moving_avg_7d
                        FROM per_day
                        ORDER BY rescue_day
                        """)
                .param("since", Db.ts(since))
                .param("zone", zone)
                .query((rs, n) -> new DailyRescue(
                        rs.getObject("rescue_day", LocalDate.class),
                        rs.getLong("meals"),
                        rs.getLong("recipients"),
                        rs.getLong("cumulative_meals"),
                        rs.getBigDecimal("moving_avg_7d")))
                .list();
    }

    /** How full each recipient is today. */
    public List<RecipientLoad> recipientLoad(Instant dayStart) {
        return jdbc.sql("""
                        SELECT r.id, r.name, r.org_type, r.daily_capacity,
                               COALESCE(SUM(a.meals), 0) AS meals_today,
                               ROUND(100.0 * COALESCE(SUM(a.meals), 0) / r.daily_capacity, 1) AS utilization_pct
                        FROM recipient r
                        LEFT JOIN allocation a
                               ON a.recipient_id = r.id
                              AND a.status <> 'CANCELLED'
                              AND a.created_at >= :dayStart
                        WHERE r.active = TRUE
                        GROUP BY r.id, r.name, r.org_type, r.daily_capacity
                        ORDER BY utilization_pct DESC, r.name
                        """)
                .param("dayStart", Db.ts(dayStart))
                .query((rs, n) -> new RecipientLoad(
                        rs.getLong("id"),
                        rs.getString("name"),
                        rs.getString("org_type"),
                        rs.getInt("daily_capacity"),
                        rs.getLong("meals_today"),
                        rs.getBigDecimal("utilization_pct")))
                .list();
    }

    /** At what local hour food expires unclaimed: tells donors when to post earlier. */
    public List<WasteByHour> wasteByHour(String zone) {
        return jdbc.sql("""
                        WITH wasted AS (
                            SELECT CAST(EXTRACT(HOUR FROM (l.expires_at AT TIME ZONE :zone)) AS INT) AS hour_of_day,
                                   l.remaining_meals
                            FROM food_listing l
                            WHERE l.status = 'EXPIRED'
                              AND l.remaining_meals > 0
                        )
                        SELECT hour_of_day,
                               COUNT(*)             AS listings,
                               SUM(remaining_meals) AS meals_wasted
                        FROM wasted
                        GROUP BY hour_of_day
                        ORDER BY meals_wasted DESC, hour_of_day
                        """)
                .param("zone", zone)
                .query((rs, n) -> new WasteByHour(
                        rs.getInt("hour_of_day"),
                        rs.getLong("listings"),
                        rs.getLong("meals_wasted")))
                .list();
    }

    /** Production evidence for the algorithm choice: rescue rate and distance per strategy. */
    public List<StrategyStats> strategyComparison() {
        return jdbc.sql("""
                        SELECT strategy,
                               COUNT(*)             AS runs,
                               SUM(meals_available) AS meals_available,
                               SUM(meals_allocated) AS meals_allocated,
                               ROUND(100.0 * SUM(meals_allocated) / NULLIF(SUM(meals_available), 0), 1) AS rescue_rate_pct,
                               ROUND(SUM(total_meal_km) / NULLIF(SUM(meals_allocated), 0), 3)          AS km_per_meal,
                               ROUND(AVG(duration_ms), 1)                                               AS avg_duration_ms
                        FROM matching_run
                        GROUP BY strategy
                        ORDER BY strategy
                        """)
                .query((rs, n) -> new StrategyStats(
                        rs.getString("strategy"),
                        rs.getLong("runs"),
                        rs.getLong("meals_available"),
                        rs.getLong("meals_allocated"),
                        rs.getBigDecimal("rescue_rate_pct"),
                        rs.getBigDecimal("km_per_meal"),
                        rs.getBigDecimal("avg_duration_ms")))
                .list();
    }
}
