package com.foodbridge.repository;

import com.foodbridge.domain.OrgType;
import com.foodbridge.domain.Recipient;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class RecipientRepository {

    private static final String SELECT = """
            SELECT id, name, org_type, email, phone, latitude, longitude, daily_capacity,
                   accepts_veg, accepts_non_veg, has_refrigeration, active, created_at
            FROM recipient
            """;

    private static final RowMapper<Recipient> MAPPER = (rs, n) -> new Recipient(
            rs.getLong("id"),
            rs.getString("name"),
            OrgType.valueOf(rs.getString("org_type")),
            rs.getString("email"),
            rs.getString("phone"),
            rs.getDouble("latitude"),
            rs.getDouble("longitude"),
            rs.getInt("daily_capacity"),
            rs.getBoolean("accepts_veg"),
            rs.getBoolean("accepts_non_veg"),
            rs.getBoolean("has_refrigeration"),
            rs.getBoolean("active"),
            Db.odt(rs, "created_at"));

    private final JdbcClient jdbc;

    public RecipientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(String name, OrgType type, String email, String phone, double latitude, double longitude,
                       int dailyCapacity, boolean acceptsVeg, boolean acceptsNonVeg, boolean hasRefrigeration) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO recipient (name, org_type, email, phone, latitude, longitude, daily_capacity,
                                               accepts_veg, accepts_non_veg, has_refrigeration)
                        VALUES (:name, :type, :email, :phone, :lat, :lon, :capacity, :veg, :nonVeg, :fridge)
                        """)
                .param("name", name)
                .param("type", type.name())
                .param("email", email)
                .param("phone", phone)
                .param("lat", latitude)
                .param("lon", longitude)
                .param("capacity", dailyCapacity)
                .param("veg", acceptsVeg)
                .param("nonVeg", acceptsNonVeg)
                .param("fridge", hasRefrigeration)
                .update(keys, "id");
        return keys.getKeyAs(Long.class);
    }

    public Optional<Recipient> findById(long id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(MAPPER).optional();
    }

    public List<Recipient> findAll() {
        return jdbc.sql(SELECT + " ORDER BY id").query(MAPPER).list();
    }

    public int setActive(long id, boolean active) {
        return jdbc.sql("UPDATE recipient SET active = :active WHERE id = :id")
                .param("active", active).param("id", id).update();
    }

    /**
     * Active recipients that can still take food today: daily capacity minus what they were
     * already sent since {@code dayStart} (cancelled allocations give capacity back).
     */
    public List<RecipientCapacity> findWithRemainingCapacity(Instant dayStart) {
        return jdbc.sql("""
                        SELECT r.id, r.name, r.latitude, r.longitude,
                               r.accepts_veg, r.accepts_non_veg, r.has_refrigeration,
                               r.daily_capacity - COALESCE(t.received, 0) AS remaining_capacity
                        FROM recipient r
                        LEFT JOIN (
                            SELECT a.recipient_id, SUM(a.meals) AS received
                            FROM allocation a
                            WHERE a.created_at >= :dayStart
                              AND a.status <> 'CANCELLED'
                            GROUP BY a.recipient_id
                        ) t ON t.recipient_id = r.id
                        WHERE r.active = TRUE
                          AND r.daily_capacity - COALESCE(t.received, 0) > 0
                        ORDER BY r.id
                        """)
                .param("dayStart", Db.ts(dayStart))
                .query((rs, n) -> new RecipientCapacity(
                        rs.getLong("id"),
                        rs.getString("name"),
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude"),
                        rs.getBoolean("accepts_veg"),
                        rs.getBoolean("accepts_non_veg"),
                        rs.getBoolean("has_refrigeration"),
                        rs.getInt("remaining_capacity")))
                .list();
    }
}
