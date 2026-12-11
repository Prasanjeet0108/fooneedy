package com.foodbridge.repository;

import com.foodbridge.domain.Allocation;
import com.foodbridge.domain.AllocationStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class AllocationRepository {

    private static final String SELECT = """
            SELECT a.id, a.listing_id, l.title AS listing_title, a.recipient_id, r.name AS recipient_name,
                   a.matching_run_id, a.meals, a.distance_km, a.eta_minutes, a.status,
                   a.created_at, a.picked_up_at, a.delivered_at
            FROM allocation a
            JOIN food_listing l ON l.id = a.listing_id
            JOIN recipient r    ON r.id = a.recipient_id
            """;

    private static final RowMapper<Allocation> MAPPER = (rs, n) -> new Allocation(
            rs.getLong("id"),
            rs.getLong("listing_id"),
            rs.getString("listing_title"),
            rs.getLong("recipient_id"),
            rs.getString("recipient_name"),
            Db.nullableLong(rs, "matching_run_id"),
            rs.getInt("meals"),
            rs.getBigDecimal("distance_km"),
            rs.getInt("eta_minutes"),
            AllocationStatus.valueOf(rs.getString("status")),
            Db.odt(rs, "created_at"),
            Db.odt(rs, "picked_up_at"),
            Db.odt(rs, "delivered_at"));

    private final JdbcClient jdbc;

    public AllocationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(long listingId, long recipientId, long runId, int meals, double distanceKm,
                       int etaMinutes, Instant createdAt) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO allocation (listing_id, recipient_id, matching_run_id, meals,
                                                distance_km, eta_minutes, created_at)
                        VALUES (:listingId, :recipientId, :runId, :meals, :km, :eta, :createdAt)
                        """)
                .param("listingId", listingId)
                .param("recipientId", recipientId)
                .param("runId", runId)
                .param("meals", meals)
                .param("km", BigDecimal.valueOf(distanceKm).setScale(2, RoundingMode.HALF_UP))
                .param("eta", etaMinutes)
                .param("createdAt", Db.ts(createdAt))
                .update(keys, "id");
        return keys.getKeyAs(Long.class);
    }

    public Optional<Allocation> findById(long id) {
        return jdbc.sql(SELECT + " WHERE a.id = :id").param("id", id).query(MAPPER).optional();
    }

    public List<Allocation> findByRecipient(long recipientId, int limit) {
        return jdbc.sql(SELECT + " WHERE a.recipient_id = :rid ORDER BY a.created_at DESC, a.id DESC LIMIT :limit")
                .param("rid", recipientId).param("limit", limit).query(MAPPER).list();
    }

    public List<Allocation> findByRun(long runId) {
        return jdbc.sql(SELECT + " WHERE a.matching_run_id = :runId ORDER BY a.id")
                .param("runId", runId).query(MAPPER).list();
    }

    public List<Allocation> findByListing(long listingId) {
        return jdbc.sql(SELECT + " WHERE a.listing_id = :lid ORDER BY a.id")
                .param("lid", listingId).query(MAPPER).list();
    }

    public List<Allocation> findRecent(AllocationStatus status, int limit) {
        if (status == null) {
            return jdbc.sql(SELECT + " ORDER BY a.created_at DESC, a.id DESC LIMIT :limit")
                    .param("limit", limit).query(MAPPER).list();
        }
        return jdbc.sql(SELECT + " WHERE a.status = :status ORDER BY a.created_at DESC, a.id DESC LIMIT :limit")
                .param("status", status.name()).param("limit", limit).query(MAPPER).list();
    }

    /**
     * Atomic state transition: the WHERE clause on the current status means two concurrent
     * requests cannot both succeed (e.g. "deliver" twice).
     */
    public boolean markPickedUp(long id, Instant at) {
        return jdbc.sql("""
                        UPDATE allocation SET status = 'PICKED_UP', picked_up_at = :at
                        WHERE id = :id AND status = 'PENDING'
                        """)
                .param("id", id).param("at", Db.ts(at)).update() == 1;
    }

    public boolean markDelivered(long id, Instant at) {
        return jdbc.sql("""
                        UPDATE allocation SET status = 'DELIVERED', delivered_at = :at
                        WHERE id = :id AND status = 'PICKED_UP'
                        """)
                .param("id", id).param("at", Db.ts(at)).update() == 1;
    }

    public boolean markCancelled(long id) {
        return jdbc.sql("UPDATE allocation SET status = 'CANCELLED' WHERE id = :id AND status = 'PENDING'")
                .param("id", id).update() == 1;
    }
}
