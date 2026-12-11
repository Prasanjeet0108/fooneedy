package com.foodbridge.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/**
 * A lease stored in the database (like ShedLock). When several app instances run behind a
 * load balancer, only the one holding the lease runs the matching engine; a crashed holder's
 * lease simply runs out. Uses one conditional UPDATE, which the database executes atomically.
 */
@Repository
public class MatchingLockRepository {

    private static final Instant RELEASED = Instant.parse("2000-01-01T00:00:00Z");

    private final JdbcClient jdbc;

    public MatchingLockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean tryAcquire(String owner, Instant now, Instant until) {
        return jdbc.sql("""
                        UPDATE matching_lock
                        SET locked_by = :owner, locked_until = :until
                        WHERE id = 1 AND (locked_until <= :now OR locked_by = :owner)
                        """)
                .param("owner", owner)
                .param("until", Db.ts(until))
                .param("now", Db.ts(now))
                .update() == 1;
    }

    public void release(String owner) {
        jdbc.sql("UPDATE matching_lock SET locked_by = NULL, locked_until = :released WHERE id = 1 AND locked_by = :owner")
                .param("released", Db.ts(RELEASED))
                .param("owner", owner)
                .update();
    }
}
