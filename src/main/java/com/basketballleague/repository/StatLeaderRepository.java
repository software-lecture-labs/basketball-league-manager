package com.basketballleague.repository;

import java.util.List;

/**
 * Read contract for scoring leaders (issue #65). Services depend on this interface, not on the JPA implementation
 * ({@link JpaStatLeaderRepository}).
 */
public interface StatLeaderRepository {

    /**
     * Up to {@code limit} players of the season ordered by points per confirmed game, descending; ties are broken
     * by total points, then by player name and id.
     */
    List<ScoringLeaderRow> findTopScoringLeaders(long seasonId, int limit);
}
