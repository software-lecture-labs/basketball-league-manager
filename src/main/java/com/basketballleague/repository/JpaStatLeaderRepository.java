package com.basketballleague.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * JPA implementation of {@link StatLeaderRepository}: single-query aggregate reads for scoring leaders (issue #65).
 * Uses native SQL so player stats, games, players and teams are joined and aggregated in one round-trip without
 * lazy-collection N+1 queries.
 */
@ApplicationScoped
public class JpaStatLeaderRepository implements StatLeaderRepository {

    private static final String TOP_SCORING_LEADERS_SQL = """
            SELECT p.id,
                   p.first_name,
                   p.last_name,
                   p.jersey_number,
                   p.position,
                   t.id,
                   t.name,
                   t.city,
                   COUNT(*) AS games_played,
                   SUM(pgs.points) AS total_points
            FROM player_game_stats pgs
            JOIN games g ON g.id = pgs.game_id
            JOIN players p ON p.id = pgs.player_id
            JOIN teams t ON t.id = p.team_id
            WHERE g.season_id = ?1
              AND g.status = 'CONFIRMED'
            GROUP BY p.id, p.first_name, p.last_name, p.jersey_number, p.position, t.id, t.name, t.city
            ORDER BY (SUM(pgs.points)::double precision / COUNT(*)) DESC,
                     SUM(pgs.points) DESC,
                     p.last_name ASC,
                     p.first_name ASC,
                     p.id ASC
            LIMIT ?2
            """;

    private final EntityManager em;

    /** Required by CDI to create the proxy; never used to serve calls. */
    protected JpaStatLeaderRepository() {
        this.em = null;
    }

    @Inject
    public JpaStatLeaderRepository(EntityManager em) {
        this.em = Objects.requireNonNull(em, "EntityManager must not be null");
    }

    /**
     * Returns up to {@code limit} players in {@code seasonId} ordered by confirmed-game points per game (PPG)
     * descending, breaking ties by total confirmed points, then player name and id. Runs in one SQL query.
     */
    @Override
    public List<ScoringLeaderRow> findTopScoringLeaders(long seasonId, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Limit must be positive, was " + limit);
        }
        final List<?> rows = em.createNativeQuery(TOP_SCORING_LEADERS_SQL)
                .setParameter(1, seasonId)
                .setParameter(2, limit)
                .getResultList();
        final List<ScoringLeaderRow> result = new ArrayList<>(rows.size());
        for (Object entry : rows) {
            result.add(toRow((Object[]) entry));
        }
        return List.copyOf(result);
    }

    private static ScoringLeaderRow toRow(Object[] columns) {
        return new ScoringLeaderRow(
                toLong(columns[0]),
                (String) columns[1],
                (String) columns[2],
                toIntExact(columns[3]),
                (String) columns[4],
                toLong(columns[5]),
                (String) columns[6],
                (String) columns[7],
                toIntExact(columns[8]),
                toIntExact(columns[9]));
    }

    private static long toLong(Object value) {
        return ((Number) value).longValue();
    }

    private static int toIntExact(Object value) {
        if (value instanceof Integer integer) {
            return integer;
        }
        return Math.toIntExact(((Number) value).longValue());
    }
}
