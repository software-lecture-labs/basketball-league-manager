package com.basketballleague.repository;

import com.basketballleague.entity.Game;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Game} aggregates. Services depend on this interface, not on the JPA
 * implementation ({@link JpaGameRepository}).
 */
public interface GameRepository {

    /** Stores new games, such as a whole fixture, with their generated ids available on return. */
    List<Game> saveAll(List<Game> games);

    Optional<Game> findById(long id);

    /**
     * Raises the game's version even when only its quarter scores or player points changed, so a confirmation
     * with a stale version is rejected (ADR-0004).
     */
    void forceVersionIncrement(Game game);

    /** The season's games ordered by round, then in the order they were generated. */
    List<Game> findBySeasonId(long seasonId);

    /** The season's confirmed games; only these count in the standings (ADR-0001). */
    List<Game> findConfirmedBySeasonId(long seasonId);

    /** At most {@code limit} of the team's latest confirmed games in a season, newest round first. */
    List<Game> findRecentConfirmedBySeasonAndTeamId(long seasonId, long teamId, int limit);
}
