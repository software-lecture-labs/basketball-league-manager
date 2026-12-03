package com.basketballleague.repository;

import com.basketballleague.entity.Player;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Player} entities, limited to what the services use. Services depend on this
 * interface, not on the JPA implementation ({@link JpaPlayerRepository}).
 */
public interface PlayerRepository {

    /** Inserts a new player or updates an existing one; a new player's id is available on return. */
    Player save(Player player);

    Optional<Player> findById(Long id);

    /** The players with the given ids in one query; unknown ids are skipped. */
    List<Player> findByIds(Collection<Long> ids);

    /** One page of a team's players ordered by jersey number. */
    List<Player> findPageByTeamId(long teamId, int firstResult, int maxResults);

    long countByTeamId(long teamId);

    boolean existsByTeamIdAndJerseyNumber(long teamId, int jerseyNumber);
}
