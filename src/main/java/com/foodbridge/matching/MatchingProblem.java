package com.foodbridge.matching;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * One snapshot of the world handed to a strategy: open listings, recipients with spare
 * capacity, and every <em>feasible</em> route between them.
 *
 * <p>A route listing -> recipient is feasible when
 * <ul>
 *   <li>the recipient accepts the diet type (veg / non-veg),</li>
 *   <li>cold food only goes to recipients with refrigeration,</li>
 *   <li>the distance is within {@link MatchingRules#maxRadiusKm()},</li>
 *   <li>{@code now + eta + safetyMargin <= expiresAt}: the food arrives while still safe.</li>
 * </ul>
 * Feasibility is computed once here, so all strategies are compared on the same graph.
 */
public final class MatchingProblem {

    private final List<ListingNode> listings;
    private final List<RecipientNode> recipients;
    private final MatchingRules rules;
    private final Instant now;
    private final List<List<Route>> routesByListing;
    private final int routeCount;

    private MatchingProblem(List<ListingNode> listings, List<RecipientNode> recipients,
                            MatchingRules rules, Instant now) {
        this.listings = List.copyOf(listings);
        this.recipients = List.copyOf(recipients);
        this.rules = rules;
        this.now = now;

        List<List<Route>> byListing = new ArrayList<>(this.listings.size());
        int count = 0;
        for (int i = 0; i < this.listings.size(); i++) {
            ListingNode listing = this.listings.get(i);
            List<Route> routes = new ArrayList<>();
            for (int j = 0; j < this.recipients.size(); j++) {
                Route route = routeIfFeasible(i, listing, j, this.recipients.get(j));
                if (route != null) {
                    routes.add(route);
                }
            }
            routes.sort(Comparator.comparingDouble(Route::distanceKm));
            byListing.add(Collections.unmodifiableList(routes));
            count += routes.size();
        }
        this.routesByListing = Collections.unmodifiableList(byListing);
        this.routeCount = count;
    }

    public static MatchingProblem of(List<ListingNode> listings, List<RecipientNode> recipients,
                                     MatchingRules rules, Instant now) {
        return new MatchingProblem(listings, recipients, rules, now);
    }

    private Route routeIfFeasible(int i, ListingNode listing, int j, RecipientNode recipient) {
        if (recipient.capacity() <= 0 || !recipient.accepts(listing.dietType())) {
            return null;
        }
        if (listing.requiresRefrigeration() && !recipient.hasRefrigeration()) {
            return null;
        }
        double km = Geo.haversineKm(listing.latitude(), listing.longitude(),
                recipient.latitude(), recipient.longitude());
        if (km > rules.maxRadiusKm()) {
            return null;
        }
        int eta = rules.etaMinutes(km);
        Instant safeArrivalDeadline = listing.expiresAt().minus(Duration.ofMinutes(rules.safetyMarginMinutes()));
        if (now.plus(Duration.ofMinutes(eta)).isAfter(safeArrivalDeadline)) {
            return null;
        }
        return new Route(i, j, km, eta);
    }

    public List<ListingNode> listings() {
        return listings;
    }

    public List<RecipientNode> recipients() {
        return recipients;
    }

    public MatchingRules rules() {
        return rules;
    }

    public Instant now() {
        return now;
    }

    /** Feasible routes for listing {@code i}, nearest recipient first. */
    public List<Route> routesFor(int listingIndex) {
        return routesByListing.get(listingIndex);
    }

    public int routeCount() {
        return routeCount;
    }

    public int totalMeals() {
        return listings.stream().mapToInt(ListingNode::meals).sum();
    }

    /** Minutes of shelf life left for listing {@code i} (never negative). */
    public long minutesToExpiry(int listingIndex) {
        return Math.max(0, Duration.between(now, listings.get(listingIndex).expiresAt()).toMinutes());
    }
}
