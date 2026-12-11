package com.foodbridge.service;

import com.foodbridge.config.FoodBridgeProperties;
import com.foodbridge.domain.Allocation;
import com.foodbridge.domain.DietType;
import com.foodbridge.domain.Donor;
import com.foodbridge.matching.StrategyType;
import com.foodbridge.repository.AllocationRepository;
import com.foodbridge.repository.DonorRepository;
import com.foodbridge.repository.FoodListingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Demo profile only. Donors and recipients come from db/demo SQL. This class then:
 * <ol>
 *   <li>replays a week of history through the <em>real</em> matching engine (alternating
 *       strategies), so the analytics endpoints have meaningful data on first start;</li>
 *   <li>posts fresh food for today, waiting for you to call {@code POST /api/matching/run}.</li>
 * </ol>
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private record Batch(String title, DietType diet, int meals, boolean cold, int prepMinutesAgo,
                         int shelfLifeMinutes) {
    }

    private static final List<Batch> BATCHES = List.of(
            new Batch("Veg biryani and raita", DietType.VEG, 45, false, 60, 300),
            new Batch("Chicken curry with rice", DietType.NON_VEG, 30, true, 30, 300),
            new Batch("Breakfast buffet leftovers (idli, upma)", DietType.VEG, 60, false, 120, 270),
            new Batch("Paneer butter masala and rotis", DietType.VEG, 25, true, 20, 360),
            new Batch("Wedding reception surplus (mixed veg)", DietType.VEG, 120, false, 45, 300),
            new Batch("Fish fry and lemon rice", DietType.NON_VEG, 20, true, 15, 150),
            new Batch("Day-old bread and buns", DietType.VEG, 50, false, 300, 1440),
            new Batch("Dal khichdi", DietType.VEG, 35, false, 10, 240));

    private final DonorRepository donors;
    private final FoodListingRepository listings;
    private final AllocationRepository allocations;
    private final MatchingService matching;
    private final FoodBridgeProperties props;
    private final Clock clock;

    public DemoDataSeeder(DonorRepository donors, FoodListingRepository listings, AllocationRepository allocations,
                          MatchingService matching, FoodBridgeProperties props, Clock clock) {
        this.donors = donors;
        this.listings = listings;
        this.allocations = allocations;
        this.matching = matching;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        Instant now = clock.instant();
        List<Donor> all = donors.findAll();
        if (all.isEmpty()) {
            return;
        }
        if (listings.countAll() == 0) {
            seedHistory(all, now);
        }
        if (listings.countOpen(now) == 0) {
            seedToday(all, now);
        }
    }

    private void seedHistory(List<Donor> all, Instant now) {
        SplittableRandom random = new SplittableRandom(2026);
        ZoneId zone = props.zone();
        LocalDate today = now.atZone(zone).toLocalDate();
        int runs = 0;
        for (int daysAgo = 7; daysAgo >= 1; daysAgo--) {
            Instant eveningStart = today.minusDays(daysAgo).atTime(18, 0).atZone(zone).toInstant();
            int count = 5 + random.nextInt(4);
            for (int i = 0; i < count; i++) {
                Batch b = BATCHES.get(random.nextInt(BATCHES.size()));
                Donor donor = all.get(random.nextInt(all.size()));
                Instant posted = eveningStart.plus(Duration.ofMinutes(15L * i));
                Instant prepared = posted.minus(Duration.ofMinutes(b.prepMinutesAgo()));
                int meals = Math.max(5, b.meals() + random.nextInt(-10, 11));
                listings.insert(donor.id(), b.title(), b.diet(), meals, b.cold(), prepared,
                        prepared.plus(Duration.ofMinutes(b.shelfLifeMinutes())), posted);
            }
            StrategyType strategy = daysAgo % 2 == 0 ? StrategyType.GREEDY_EDF : StrategyType.MIN_COST_FLOW;
            Instant matchTime = eveningStart.plus(Duration.ofMinutes(15L * count + 5));
            MatchingRunSummary summary = matching.runAt(strategy, matchTime);
            if (summary.runId() != null) {
                runs++;
                for (Allocation a : allocations.findByRun(summary.runId())) {
                    allocations.markPickedUp(a.id(), matchTime.plus(Duration.ofMinutes(10)));
                    allocations.markDelivered(a.id(), matchTime.plus(Duration.ofMinutes(a.etaMinutes())));
                }
            }
        }
        listings.expireOverdue(now);
        log.info("Demo profile: replayed 7 days of history ({} matching runs)", runs);
    }

    private void seedToday(List<Donor> all, Instant now) {
        for (int i = 0; i < BATCHES.size(); i++) {
            Batch b = BATCHES.get(i);
            Donor donor = all.get(i % all.size());
            Instant prepared = now.minus(Duration.ofMinutes(Math.min(b.prepMinutesAgo(), 30)));
            listings.insert(donor.id(), b.title(), b.diet(), b.meals(), b.cold(), prepared,
                    prepared.plus(Duration.ofMinutes(b.shelfLifeMinutes())), now);
        }
        log.info("Demo profile: posted {} fresh food listings. Try POST /api/matching/run", BATCHES.size());
    }
}
