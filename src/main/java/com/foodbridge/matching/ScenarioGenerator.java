package com.foodbridge.matching;

import com.foodbridge.domain.DietType;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Builds reproducible synthetic cities (same seed = same city) for benchmarks, the
 * {@code /api/matching/simulate} endpoint and property-based tests.
 */
public final class ScenarioGenerator {

    /** Default city centre (Bengaluru, India). */
    public static final double DEFAULT_LAT = 12.9716;
    public static final double DEFAULT_LON = 77.5946;

    public record Scenario(List<ListingNode> listings, List<RecipientNode> recipients, Instant now) {
    }

    private ScenarioGenerator() {
    }

    public static Scenario generate(int listingCount, int recipientCount, long seed, Instant now) {
        return generate(listingCount, recipientCount, seed, now, DEFAULT_LAT, DEFAULT_LON, 12.0);
    }

    public static Scenario generate(int listingCount, int recipientCount, long seed, Instant now,
                                    double centerLat, double centerLon, double radiusKm) {
        SplittableRandom random = new SplittableRandom(seed);
        List<ListingNode> listings = new ArrayList<>(listingCount);
        for (int i = 0; i < listingCount; i++) {
            double[] p = randomPoint(random, centerLat, centerLon, radiusKm);
            DietType diet = random.nextDouble() < 0.65 ? DietType.VEG : DietType.NON_VEG;
            boolean cold = random.nextDouble() < 0.25;
            int meals = random.nextInt(5, 81);
            Instant expires = now.plus(Duration.ofMinutes(random.nextInt(45, 481)));
            listings.add(new ListingNode(i + 1, p[0], p[1], diet, cold, meals, expires));
        }
        List<RecipientNode> recipients = new ArrayList<>(recipientCount);
        for (int j = 0; j < recipientCount; j++) {
            double[] p = randomPoint(random, centerLat, centerLon, radiusKm);
            boolean veg = random.nextDouble() < 0.95;
            boolean nonVeg = !veg || random.nextDouble() < 0.70;
            boolean fridge = random.nextDouble() < 0.40;
            int capacity = random.nextInt(20, 151);
            recipients.add(new RecipientNode(j + 1, p[0], p[1], veg, nonVeg, fridge, capacity));
        }
        return new Scenario(listings, recipients, now);
    }

    /** Uniform random point inside a disc of {@code radiusKm} around the centre. */
    private static double[] randomPoint(SplittableRandom random, double lat, double lon, double radiusKm) {
        double r = radiusKm * Math.sqrt(random.nextDouble());
        double theta = random.nextDouble() * 2 * Math.PI;
        double dLat = (r * Math.cos(theta)) / 110.574;
        double dLon = (r * Math.sin(theta)) / (111.320 * Math.cos(Math.toRadians(lat)));
        return new double[]{lat + dLat, lon + dLon};
    }
}
