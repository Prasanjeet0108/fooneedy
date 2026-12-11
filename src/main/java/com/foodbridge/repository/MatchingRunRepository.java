package com.foodbridge.repository;

import com.foodbridge.matching.MatchingResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Repository
public class MatchingRunRepository {

    private final JdbcClient jdbc;

    public MatchingRunRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(MatchingResult result, int listings, int recipients, Instant startedAt, Instant finishedAt) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO matching_run (strategy, started_at, finished_at, listings_considered,
                                                  recipients_considered, meals_available, meals_allocated,
                                                  total_meal_km, duration_ms)
                        VALUES (:strategy, :startedAt, :finishedAt, :listings, :recipients,
                                :available, :allocated, :mealKm, :durationMs)
                        """)
                .param("strategy", result.strategy().name())
                .param("startedAt", Db.ts(startedAt))
                .param("finishedAt", Db.ts(finishedAt))
                .param("listings", listings)
                .param("recipients", recipients)
                .param("available", result.mealsAvailable())
                .param("allocated", result.mealsAllocated())
                .param("mealKm", BigDecimal.valueOf(result.totalMealKm()).setScale(2, RoundingMode.HALF_UP))
                .param("durationMs", result.durationMicros() / 1_000)
                .update(keys, "id");
        return keys.getKeyAs(Long.class);
    }
}
