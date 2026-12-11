package com.foodbridge.service;

import com.foodbridge.domain.Allocation;
import com.foodbridge.domain.AllocationStatus;
import com.foodbridge.domain.FoodListing;
import com.foodbridge.domain.ListingStatus;
import com.foodbridge.matching.StrategyType;
import com.foodbridge.repository.AnalyticsRepository;
import com.foodbridge.repository.FoodListingRepository;
import com.foodbridge.repository.MatchingLockRepository;
import com.foodbridge.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs the matching engine against the real schema (H2 by default, PostgreSQL in CI). */
@SpringBootTest
@Import(TestData.class)
class MatchingServiceIntegrationTest {

    @Autowired MatchingService matching;
    @Autowired AllocationService allocations;
    @Autowired AnalyticsService analytics;
    @Autowired FoodListingRepository listings;
    @Autowired MatchingLockRepository lock;
    @Autowired TestData data;
    @Autowired Clock clock;

    @BeforeEach
    void clean() {
        data.reset();
    }

    @Test
    void allocatesFoodAndUpdatesListingsInOneRun() {
        Instant now = clock.instant();
        long donor = data.donor();
        long r1 = data.recipient(1, 30, false);
        long r2 = data.recipient(2, 100, false);
        long listing = data.listing(donor, 50, now, Duration.ofHours(4));

        MatchingRunSummary summary = matching.run(StrategyType.MIN_COST_FLOW);

        assertThat(summary.status()).isEqualTo(MatchingRunSummary.Status.COMPLETED);
        assertThat(summary.mealsAllocated()).isEqualTo(50);
        assertThat(summary.runId()).isNotNull();

        FoodListing after = listings.findById(listing).orElseThrow();
        assertThat(after.remainingMeals()).isZero();
        assertThat(after.status()).isEqualTo(ListingStatus.ALLOCATED);
        assertThat(after.version()).isEqualTo(1);

        List<Allocation> created = allocations.forListing(listing);
        assertThat(created).extracting(Allocation::meals).containsExactlyInAnyOrder(30, 20);   // nearest fills first
        assertThat(created).filteredOn(a -> a.recipientId() == r1).singleElement()
                .satisfies(a -> assertThat(a.meals()).isEqualTo(30));
        assertThat(created).allSatisfy(a -> {
            assertThat(a.status()).isEqualTo(AllocationStatus.PENDING);
            assertThat(a.matchingRunId()).isEqualTo(summary.runId());
        });
        assertThat(r2).isPositive();
    }

    @Test
    void dailyCapacityIsRespectedAcrossRuns() {
        Instant now = clock.instant();
        long donor = data.donor();
        data.recipient(1, 30, false);
        long listing = data.listing(donor, 50, now, Duration.ofHours(4));

        MatchingRunSummary first = matching.run(StrategyType.GREEDY_EDF);
        MatchingRunSummary second = matching.run(StrategyType.GREEDY_EDF);

        assertThat(first.mealsAllocated()).isEqualTo(30);
        assertThat(listings.findById(listing).orElseThrow())
                .satisfies(l -> {
                    assertThat(l.remainingMeals()).isEqualTo(20);
                    assertThat(l.status()).isEqualTo(ListingStatus.PARTIALLY_ALLOCATED);
                });
        assertThat(second.status()).isEqualTo(MatchingRunSummary.Status.NOTHING_TO_MATCH);
        assertThat(second.message()).contains("capacity");
    }

    @Test
    void cancellingAnAllocationReturnsMealsToThePool() {
        Instant now = clock.instant();
        long donor = data.donor();
        data.recipient(1, 100, false);
        long listing = data.listing(donor, 40, now, Duration.ofHours(4));
        matching.run(null);
        Allocation allocation = allocations.forListing(listing).getFirst();

        Allocation cancelled = allocations.cancel(allocation.id());

        assertThat(cancelled.status()).isEqualTo(AllocationStatus.CANCELLED);
        FoodListing restored = listings.findById(listing).orElseThrow();
        assertThat(restored.remainingMeals()).isEqualTo(40);
        assertThat(restored.status()).isEqualTo(ListingStatus.AVAILABLE);

        // cancelled meals no longer count against the recipient: the next run re-allocates them
        assertThat(matching.run(null).mealsAllocated()).isEqualTo(40);
    }

    @Test
    void allocationLifecycleIsEnforced() {
        Instant now = clock.instant();
        data.recipient(1, 100, false);
        long listing = data.listing(data.donor(), 10, now, Duration.ofHours(4));
        matching.run(null);
        long id = allocations.forListing(listing).getFirst().id();

        assertThatThrownBy(() -> allocations.deliver(id))
                .isInstanceOf(ConflictException.class).hasMessageContaining("PENDING");
        assertThat(allocations.pickUp(id).pickedUpAt()).isNotNull();
        assertThat(allocations.deliver(id).status()).isEqualTo(AllocationStatus.DELIVERED);
        assertThatThrownBy(() -> allocations.cancel(id)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> allocations.pickUp(999_999)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void expiredFoodIsMarkedAndCountsAsWaste() {
        Instant now = clock.instant();
        long donor = data.donor();
        data.recipient(1, 100, false);
        long old = data.expiredListing(donor, 25, now);

        MatchingRunSummary summary = matching.run(null);

        assertThat(summary.listingsExpired()).isEqualTo(1);
        assertThat(listings.findById(old).orElseThrow().status()).isEqualTo(ListingStatus.EXPIRED);
        assertThat(analytics.impact().totals().mealsWasted()).isEqualTo(25);
        assertThat(analytics.wasteByHour()).singleElement()
                .satisfies(w -> assertThat(w.mealsWasted()).isEqualTo(25));
    }

    @Test
    void onlyOneInstanceRunsAtATime() {
        Instant now = clock.instant();
        assertThat(lock.tryAcquire("other-instance", now, now.plus(Duration.ofMinutes(2)))).isTrue();

        assertThat(matching.run(null).status()).isEqualTo(MatchingRunSummary.Status.SKIPPED_LOCKED);

        lock.release("other-instance");
        assertThat(matching.run(null).status()).isNotEqualTo(MatchingRunSummary.Status.SKIPPED_LOCKED);
    }

    @Test
    void optimisticLockingRejectsStaleVersions() {
        Instant now = clock.instant();
        long listing = data.listing(data.donor(), 10, now, Duration.ofHours(4));

        assertThat(listings.consumeMeals(listing, 0, 4)).isTrue();
        assertThat(listings.consumeMeals(listing, 0, 4)).as("version 0 is stale now").isFalse();
        assertThat(listings.consumeMeals(listing, 1, 7)).as("not enough meals left").isFalse();
        assertThat(listings.findById(listing).orElseThrow().remainingMeals()).isEqualTo(6);
    }

    @Test
    void analyticsQueriesAgreeWithTheData() {
        Instant now = clock.instant();
        long busy = data.donor();
        long quiet = data.donor();
        data.recipient(1, 500, false);
        data.listing(busy, 60, now, Duration.ofHours(4));
        data.listing(busy, 40, now, Duration.ofHours(5));
        data.listing(quiet, 10, now, Duration.ofHours(3));
        matching.run(StrategyType.GREEDY_EDF);

        AnalyticsService.Impact impact = analytics.impact();
        assertThat(impact.totals().mealsRescued()).isEqualTo(110);
        assertThat(impact.totals().mealsPosted()).isEqualTo(110);
        assertThat(impact.rescueRatePct()).isEqualTo(100.0);
        assertThat(impact.co2eAvoidedKg()).isEqualTo(110 * 0.4 * 2.5);

        List<AnalyticsRepository.DonorRank> board = analytics.leaderboard(10);
        assertThat(board).extracting(AnalyticsRepository.DonorRank::donorId).containsExactly(busy, quiet);
        assertThat(board).extracting(AnalyticsRepository.DonorRank::rank).containsExactly(1, 2);

        assertThat(analytics.daily(7)).singleElement()
                .satisfies(d -> assertThat(d.cumulativeMeals()).isEqualTo(110));
        assertThat(analytics.recipientLoadToday()).singleElement()
                .satisfies(r -> assertThat(r.utilizationPct()).isEqualByComparingTo("22.0"));
        assertThat(analytics.strategies()).singleElement()
                .satisfies(s -> assertThat(s.strategy()).isEqualTo("GREEDY_EDF"));
    }
}
