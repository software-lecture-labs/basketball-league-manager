package com.basketballleague.repository;

import com.basketballleague.entity.Team;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Team} entities, limited to what the services use. Services depend on this
 * interface, not on the JPA implementation ({@link JpaTeamRepository}).
 */
public interface TeamRepository {

    /** Inserts a new team or updates an existing one; a new team's id is available on return. */
    Team save(Team team);

    Optional<Team> findById(Long id);

    Optional<Team> findByName(String name);

    /** One page of teams ordered by name. */
    List<Team> findPage(int firstResult, int maxResults);

    /** The teams with the given ids, ordered by name, in one query; unknown ids are skipped. */
    List<Team> findByIds(Collection<Long> ids);

    long count();
}
