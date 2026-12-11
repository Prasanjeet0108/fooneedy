package com.foodbridge.service;

import com.foodbridge.config.FoodBridgeProperties;
import com.foodbridge.matching.Assignment;
import com.foodbridge.matching.ListingNode;
import com.foodbridge.matching.MatchingProblem;
import com.foodbridge.matching.MatchingResult;
import com.foodbridge.matching.MatchingRules;
import com.foodbridge.matching.MatchingStrategy;
import com.foodbridge.matching.RecipientNode;
import com.foodbridge.matching.StrategyType;
import com.foodbridge.notification.AllocationNotice;
import com.foodbridge.notification.Notifier;
import com.foodbridge.repository.AllocationRepository;
import com.foodbridge.repository.FoodListingRepository;
import com.foodbridge.repository.MatchingLockRepository;
import com.foodbridge.repository.MatchingRunRepository;
import com.foodbridge.repository.OpenListing;
import com.foodbridge.repository.RecipientCapacity;
import com.foodbridge.repository.RecipientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Runs the matching engine against live data:
 * <ol>
 *   <li>take the cluster-wide lease (only one instance matches at a time),</li>
 *   <li>expire food whose time is up,</li>
 *   <li>load open listings and recipients with spare capacity today (SQL),</li>
 *   <li>solve with the chosen strategy (pure Java, no I/O),</li>
 *   <li>persist the run, decrement listings (optimistic locking) and insert allocations in ONE transaction,</li>
 *   <li>after commit, notify recipients (SNS in production).</li>
 * </ol>
 */
@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);

    private final FoodListingRepository listings;
    private final RecipientRepository recipients;
    private final AllocationRepository allocations;
    private final MatchingRunRepository runs;
    private final MatchingLockRepository lock;
    private final Map<StrategyType, MatchingStrategy> strategies = new EnumMap<>(StrategyType.class);
    private final Notifier notifier;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final FoodBridgeProperties props;
    private final String instanceId = "instance-" + UUID.randomUUID();

    public MatchingService(FoodListingRepository listings, RecipientRepository recipients,
                           AllocationRepository allocations, MatchingRunRepository runs,
                           MatchingLockRepository lock, List<MatchingStrategy> strategyBeans, Notifier notifier,
                           TransactionTemplate transaction, Clock clock, FoodBridgeProperties props) {
        this.listings = listings;
        this.recipients = recipients;
        this.allocations = allocations;
        this.runs = runs;
        this.lock = lock;
        strategyBeans.forEach(s -> strategies.put(s.type(), s));
        this.notifier = notifier;
        this.transaction = transaction;
        this.clock = clock;
        this.props = props;
    }

    public MatchingRules rules() {
        return props.matching().toRules();
    }

    public MatchingStrategy strategy(StrategyType type) {
        MatchingStrategy strategy = strategies.get(type);
        if (strategy == null) {
            throw new InvalidRequestException("Unknown strategy " + type);
        }
        return strategy;
    }

    public MatchingRunSummary run(StrategyType requested) {
        return runAt(requested, clock.instant());
    }

    /** Run as if the current time were {@code started} (used by the scheduler via {@link #run} and by demo seeding). */
    public MatchingRunSummary runAt(StrategyType requested, Instant started) {
        StrategyType type = requested != null ? requested : props.matching().defaultStrategy();
        MatchingStrategy strategy = strategy(type);

        if (!lock.tryAcquire(instanceId, started, started.plus(props.matching().lockLease()))) {
            return MatchingRunSummary.notRun(MatchingRunSummary.Status.SKIPPED_LOCKED,
                    "Another instance is running the matching engine", type, 0, 0, 0);
        }
        try {
            int expired = listings.expireOverdue(started);
            List<OpenListing> open = listings.findOpenForMatching(started);
            List<RecipientCapacity> capacity = recipients.findWithRemainingCapacity(startOfDay(started));
            if (open.isEmpty() || capacity.isEmpty()) {
                return MatchingRunSummary.notRun(MatchingRunSummary.Status.NOTHING_TO_MATCH,
                        open.isEmpty() ? "No open listings" : "No recipient has capacity left today",
                        type, expired, open.size(), capacity.size());
            }

            MatchingProblem problem = MatchingProblem.of(toListingNodes(open), toRecipientNodes(capacity),
                    rules(), started);
            MatchingResult result = strategy.run(problem);

            List<CreatedAllocation> created;
            long runId;
            try {
                PersistedRun persisted = transaction.execute(status -> persist(result, open, capacity, started));
                runId = persisted.runId();
                created = persisted.allocations();
            } catch (ConcurrentListingUpdate e) {
                log.warn("Listing {} changed during matching; run rolled back, will retry next cycle", e.listingId);
                return MatchingRunSummary.notRun(MatchingRunSummary.Status.CONFLICT_RETRY_LATER,
                        "Listing " + e.listingId + " changed while matching; nothing was saved",
                        type, expired, open.size(), capacity.size());
            }

            notifyRecipients(created, open, capacity);
            log.info("Matching run {} ({}): {}/{} meals allocated in {} allocations",
                    runId, type, result.mealsAllocated(), result.mealsAvailable(), created.size());
            return new MatchingRunSummary(MatchingRunSummary.Status.COMPLETED, "Matching completed", runId, type,
                    expired, open.size(), capacity.size(), problem.routeCount(), result.mealsAvailable(),
                    result.mealsAllocated(), round(result.rescueRate() * 100, 1), round(result.kmPerMeal(), 3),
                    created.size(), result.durationMicros());
        } finally {
            lock.release(instanceId);
        }
    }

    private PersistedRun persist(MatchingResult result, List<OpenListing> open, List<RecipientCapacity> capacity,
                                 Instant started) {
        Instant finished = started.plusNanos(result.durationMicros() * 1_000);
        long runId = runs.insert(result, open.size(), capacity.size(), started, finished);

        Map<Long, OpenListing> listingById = open.stream()
                .collect(Collectors.toMap(OpenListing::id, Function.identity()));
        Map<Long, Integer> mealsPerListing = result.assignments().stream()
                .collect(Collectors.groupingBy(Assignment::listingId, LinkedHashMap::new,
                        Collectors.summingInt(Assignment::meals)));
        for (Map.Entry<Long, Integer> entry : mealsPerListing.entrySet()) {
            OpenListing listing = listingById.get(entry.getKey());
            if (!listings.consumeMeals(listing.id(), listing.version(), entry.getValue())) {
                throw new ConcurrentListingUpdate(listing.id());       // rolls back the whole run
            }
        }

        List<CreatedAllocation> created = new ArrayList<>();
        for (Assignment a : result.assignments()) {
            long id = allocations.insert(a.listingId(), a.recipientId(), runId, a.meals(), a.distanceKm(),
                    a.etaMinutes(), started);
            created.add(new CreatedAllocation(id, a));
        }
        return new PersistedRun(runId, created);
    }

    private void notifyRecipients(List<CreatedAllocation> created, List<OpenListing> open,
                                  List<RecipientCapacity> capacity) {
        Map<Long, OpenListing> listingById = open.stream()
                .collect(Collectors.toMap(OpenListing::id, Function.identity()));
        Map<Long, RecipientCapacity> recipientById = capacity.stream()
                .collect(Collectors.toMap(RecipientCapacity::id, Function.identity()));
        for (CreatedAllocation c : created) {
            OpenListing listing = listingById.get(c.assignment().listingId());
            RecipientCapacity recipient = recipientById.get(c.assignment().recipientId());
            try {
                notifier.allocationCreated(new AllocationNotice(c.id(), recipient.id(), recipient.name(),
                        listing.id(), listing.title(), listing.donorName(), listing.latitude(), listing.longitude(),
                        c.assignment().meals(), c.assignment().etaMinutes(), listing.expiresAt()));
            } catch (RuntimeException e) {
                // A notification failure must never undo food that is already allocated.
                log.error("Could not notify recipient {} about allocation {}", recipient.id(), c.id(), e);
            }
        }
    }

    private Instant startOfDay(Instant instant) {
        return instant.atZone(props.zone()).toLocalDate().atStartOfDay(props.zone()).toInstant();
    }

    static List<ListingNode> toListingNodes(List<OpenListing> open) {
        return open.stream()
                .map(l -> new ListingNode(l.id(), l.latitude(), l.longitude(), l.dietType(),
                        l.requiresRefrigeration(), l.remainingMeals(), l.expiresAt()))
                .toList();
    }

    static List<RecipientNode> toRecipientNodes(List<RecipientCapacity> capacity) {
        return capacity.stream()
                .map(r -> new RecipientNode(r.id(), r.latitude(), r.longitude(), r.acceptsVeg(),
                        r.acceptsNonVeg(), r.hasRefrigeration(), r.remainingCapacity()))
                .toList();
    }

    static double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }

    private record CreatedAllocation(long id, Assignment assignment) {
    }

    private record PersistedRun(long runId, List<CreatedAllocation> allocations) {
    }

    private static final class ConcurrentListingUpdate extends RuntimeException {
        private final long listingId;

        ConcurrentListingUpdate(long listingId) {
            super("Listing " + listingId + " was modified concurrently", null, false, false);
            this.listingId = listingId;
        }
    }
}
