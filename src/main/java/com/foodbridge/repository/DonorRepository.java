package com.foodbridge.repository;

import com.foodbridge.domain.Donor;
import com.foodbridge.domain.DonorType;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class DonorRepository {

    private static final String SELECT = """
            SELECT id, name, donor_type, email, phone, latitude, longitude, created_at
            FROM donor
            """;

    private static final RowMapper<Donor> MAPPER = (rs, n) -> new Donor(
            rs.getLong("id"),
            rs.getString("name"),
            DonorType.valueOf(rs.getString("donor_type")),
            rs.getString("email"),
            rs.getString("phone"),
            rs.getDouble("latitude"),
            rs.getDouble("longitude"),
            Db.odt(rs, "created_at"));

    private final JdbcClient jdbc;

    public DonorRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(String name, DonorType type, String email, String phone, double latitude, double longitude) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO donor (name, donor_type, email, phone, latitude, longitude)
                        VALUES (:name, :type, :email, :phone, :lat, :lon)
                        """)
                .param("name", name)
                .param("type", type.name())
                .param("email", email)
                .param("phone", phone)
                .param("lat", latitude)
                .param("lon", longitude)
                .update(keys, "id");
        return keys.getKeyAs(Long.class);
    }

    public Optional<Donor> findById(long id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(MAPPER).optional();
    }

    public List<Donor> findAll() {
        return jdbc.sql(SELECT + " ORDER BY id").query(MAPPER).list();
    }
}
