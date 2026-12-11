package com.foodbridge.repository;

import com.foodbridge.domain.DietType;
import com.foodbridge.domain.FoodListing;
import com.foodbridge.domain.ListingStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class FoodListingRepository {

    private static final String SELECT = """
            SELECT l.id, l.donor_id, d.name AS donor_name, l.title, l.diet_type, l.quantity_meals,
                   l.remaining_meals, l.requires_refrigeration, l.prepared_at, l.expires_at,
                   l.photo_key, l.status, l.version, l.created_at
            FROM food_listing l
            JOIN donor d ON d.id = l.donor_id
            """;

    private static final RowMapper<FoodListing> MAPPER = (rs, n) -> new FoodListing(
            rs.getLong("id"),
            rs.getLong("donor_id"),
            rs.getString("donor_name"),
            rs.getString("title"),
            DietType.valueOf(rs.getString("diet_type")),
            rs.getInt("quantity_meals"),
            rs.getInt("remaining_meals"),
            rs.getBoolean("requires_refrigeration"),
            Db.odt(rs, "prepared_at"),
            Db.odt(rs, "expires_at"),
            rs.getString("photo_key"),
            ListingStatus.valueOf(rs.getString("status")),
            rs.getInt("version"),
            Db.odt(rs, "created_at"));

    private final JdbcClient jdbc;

    public FoodListingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(long donorId, String title, DietType dietType, int meals, boolean requiresRefrigeration,
                       Instant preparedAt, Instant expiresAt, Instant createdAt) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO food_listing (donor_id, title, diet_type, quantity_meals, remaining_meals,
                                                  requires_refrigeration, prepared_at, expires_at, created_at)
                        VALUES (:donorId, :title, :diet, :meals, :meals, :cold, :preparedAt, :expiresAt, :createdAt)
                        """)
                .param("donorId", donorId)
                .param("title", title)
                .param("diet", dietType.name())
                .param("meals", meals)
                .param("cold", requiresRefrigeration)
                .param("preparedAt", Db.ts(preparedAt))
                .param("expiresAt", Db.ts(expiresAt))
                .param("createdAt", Db.ts(createdAt))
                .update(keys, "id");
        return keys.getKeyAs(Long.class);
    }

    public Optional<FoodListing> findById(long id) {
        return jdbc.sql(SELECT + " WHERE l.id = :id").param("id", id).query(MAPPER).optional();
    }

    public List<FoodListing> findRecent(ListingStatus status, int limit) {
        if (status == null) {
            return jdbc.sql(SELECT + " ORDER BY l.created_at DESC, l.id DESC LIMIT :limit")
                    .param("limit", limit).query(MAPPER).list();
        }
        return jdbc.sql(SELECT + " WHERE l.status = :status ORDER BY l.created_at DESC, l.id DESC LIMIT :limit")
                .param("status", status.name()).param("limit", limit).query(MAPPER).list();
    }

    public int countAll() {
        return jdbc.sql("SELECT COUNT(*) FROM food_listing").query(Integer.class).single();
    }

    public int countOpen(Instant now) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM food_listing
                        WHERE status IN ('AVAILABLE', 'PARTIALLY_ALLOCATED') AND expires_at > :now
                        """)
                .param("now", Db.ts(now)).query(Integer.class).single();
    }

    /** Everything the matching engine may hand out right now. Served by idx_listing_open. */
    public List<OpenListing> findOpenForMatching(Instant now) {
        return jdbc.sql("""
                        SELECT l.id, l.title, d.name AS donor_name, d.latitude, d.longitude, l.diet_type,
                               l.requires_refrigeration, l.remaining_meals, l.expires_at, l.version
                        FROM food_listing l
                        JOIN donor d ON d.id = l.donor_id
                        WHERE l.status IN ('AVAILABLE', 'PARTIALLY_ALLOCATED')
                          AND l.remaining_meals > 0
                          AND l.expires_at > :now
                        ORDER BY l.expires_at, l.id
                        """)
                .param("now", Db.ts(now))
                .query((rs, n) -> new OpenListing(
                        rs.getLong("id"),
                        rs.getString("title"),
                        rs.getString("donor_name"),
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude"),
                        DietType.valueOf(rs.getString("diet_type")),
                        rs.getBoolean("requires_refrigeration"),
                        rs.getInt("remaining_meals"),
                        Db.odt(rs, "expires_at").toInstant(),
                        rs.getInt("version")))
                .list();
    }

    /** Marks listings whose time is up as EXPIRED. Their remaining meals count as wasted. */
    public int expireOverdue(Instant now) {
        return jdbc.sql("""
                        UPDATE food_listing
                        SET status = 'EXPIRED', version = version + 1
                        WHERE status IN ('AVAILABLE', 'PARTIALLY_ALLOCATED')
                          AND expires_at <= :now
                        """)
                .param("now", Db.ts(now)).update();
    }

    /**
     * Takes {@code meals} out of a listing using optimistic locking: succeeds only if nobody
     * changed the row since it was read at {@code expectedVersion}.
     *
     * @return false if the listing was modified concurrently (caller should roll back)
     */
    public boolean consumeMeals(long id, int expectedVersion, int meals) {
        int updated = jdbc.sql("""
                        UPDATE food_listing
                        SET remaining_meals = remaining_meals - :meals,
                            status = CASE WHEN remaining_meals - :meals = 0 THEN 'ALLOCATED'
                                          ELSE 'PARTIALLY_ALLOCATED' END,
                            version = version + 1
                        WHERE id = :id
                          AND version = :version
                          AND remaining_meals >= :meals
                          AND status IN ('AVAILABLE', 'PARTIALLY_ALLOCATED')
                        """)
                .param("id", id)
                .param("version", expectedVersion)
                .param("meals", meals)
                .update();
        return updated == 1;
    }

    /** Gives meals back after an allocation is cancelled; they re-enter the pool if still fresh. */
    public int restoreMeals(long id, int meals, Instant now) {
        return jdbc.sql("""
                        UPDATE food_listing
                        SET remaining_meals = remaining_meals + :meals,
                            status = CASE
                                WHEN status = 'CANCELLED' THEN status
                                WHEN expires_at <= :now THEN 'EXPIRED'
                                WHEN remaining_meals + :meals = quantity_meals THEN 'AVAILABLE'
                                ELSE 'PARTIALLY_ALLOCATED' END,
                            version = version + 1
                        WHERE id = :id
                          AND remaining_meals + :meals <= quantity_meals
                        """)
                .param("id", id)
                .param("meals", meals)
                .param("now", Db.ts(now))
                .update();
    }

    public int cancel(long id) {
        return jdbc.sql("""
                        UPDATE food_listing
                        SET status = 'CANCELLED', version = version + 1
                        WHERE id = :id AND status IN ('AVAILABLE', 'PARTIALLY_ALLOCATED')
                        """)
                .param("id", id).update();
    }

    public int setPhotoKey(long id, String key) {
        return jdbc.sql("UPDATE food_listing SET photo_key = :key WHERE id = :id")
                .param("key", key).param("id", id).update();
    }
}
