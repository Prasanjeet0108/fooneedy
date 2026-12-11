package com.foodbridge.service;

import com.foodbridge.domain.Allocation;
import com.foodbridge.domain.AllocationStatus;
import com.foodbridge.repository.AllocationRepository;
import com.foodbridge.repository.FoodListingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/** Allocation lifecycle: PENDING -> PICKED_UP -> DELIVERED, or PENDING -> CANCELLED. */
@Service
public class AllocationService {

    private final AllocationRepository allocations;
    private final FoodListingRepository listings;
    private final Clock clock;

    public AllocationService(AllocationRepository allocations, FoodListingRepository listings, Clock clock) {
        this.allocations = allocations;
        this.listings = listings;
        this.clock = clock;
    }

    public Allocation get(long id) {
        return allocations.findById(id).orElseThrow(() -> new NotFoundException("Allocation", id));
    }

    public List<Allocation> list(AllocationStatus status, int limit) {
        return allocations.findRecent(status, limit);
    }

    public List<Allocation> forRecipient(long recipientId, int limit) {
        return allocations.findByRecipient(recipientId, limit);
    }

    public List<Allocation> forListing(long listingId) {
        return allocations.findByListing(listingId);
    }

    public Allocation pickUp(long id) {
        if (!allocations.markPickedUp(id, clock.instant())) {
            throw invalidTransition(id, "picked up", AllocationStatus.PENDING);
        }
        return get(id);
    }

    public Allocation deliver(long id) {
        if (!allocations.markDelivered(id, clock.instant())) {
            throw invalidTransition(id, "delivered", AllocationStatus.PICKED_UP);
        }
        return get(id);
    }

    /** Recipient declines: the meals go back to the listing so the next matching run can re-route them. */
    @Transactional
    public Allocation cancel(long id) {
        Allocation allocation = get(id);
        if (!allocations.markCancelled(id)) {
            throw invalidTransition(id, "cancelled", AllocationStatus.PENDING);
        }
        listings.restoreMeals(allocation.listingId(), allocation.meals(), clock.instant());
        return get(id);
    }

    private RuntimeException invalidTransition(long id, String action, AllocationStatus required) {
        Allocation current = get(id);        // throws 404 if it does not exist
        return new ConflictException("Allocation " + id + " is " + current.status()
                + "; only " + required + " allocations can be " + action);
    }
}
