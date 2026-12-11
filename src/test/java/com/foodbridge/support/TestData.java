package com.foodbridge.support;

import com.foodbridge.domain.DietType;
import com.foodbridge.domain.DonorType;
import com.foodbridge.domain.OrgType;
import com.foodbridge.repository.DonorRepository;
import com.foodbridge.repository.FoodListingRepository;
import com.foodbridge.repository.RecipientRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

/** Builds test fixtures and wipes the database between tests (works on H2 and PostgreSQL). Use with @Import. */
public class TestData {

    public static final double LAT = 12.9716;
    public static final double LON = 77.5946;
    public static final double KM = 1 / 110.574;

    private static final AtomicInteger SEQ = new AtomicInteger();

    private final JdbcClient jdbc;
    private final DonorRepository donors;
    private final RecipientRepository recipients;
    private final FoodListingRepository listings;

    public TestData(JdbcClient jdbc, DonorRepository donors, RecipientRepository recipients,
                    FoodListingRepository listings) {
        this.jdbc = jdbc;
        this.donors = donors;
        this.recipients = recipients;
        this.listings = listings;
    }

    public void reset() {
        jdbc.sql("DELETE FROM allocation").update();
        jdbc.sql("DELETE FROM matching_run").update();
        jdbc.sql("DELETE FROM food_listing").update();
        jdbc.sql("DELETE FROM recipient").update();
        jdbc.sql("DELETE FROM donor").update();
        jdbc.sql("UPDATE matching_lock SET locked_by = NULL, locked_until = :t")
                .param("t", OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)).update();
    }

    public long donor() {
        int n = SEQ.incrementAndGet();
        return donors.insert("Donor " + n, DonorType.RESTAURANT, "donor" + n + "@test.example", null, LAT, LON);
    }

    public long recipient(double kmNorth, int capacity, boolean fridge) {
        int n = SEQ.incrementAndGet();
        return recipients.insert("Recipient " + n, OrgType.NGO, "recipient" + n + "@test.example", null,
                LAT + kmNorth * KM, LON, capacity, true, true, fridge);
    }

    public long listing(long donorId, int meals, Instant now, Duration shelfLife) {
        return listings.insert(donorId, "Test food", DietType.VEG, meals, false, now.minus(Duration.ofMinutes(5)),
                now.plus(shelfLife), now);
    }

    public long expiredListing(long donorId, int meals, Instant now) {
        return listings.insert(donorId, "Old food", DietType.VEG, meals, false, now.minus(Duration.ofHours(5)),
                now.minus(Duration.ofMinutes(1)), now.minus(Duration.ofHours(4)));
    }
}
