package com.basketballleague.repository;

import com.basketballleague.entity.Season;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Season} aggregates. Services depend on this interface, not on the JPA
 * implementation ({@link JpaSeasonRepository}).
 */
public interface SeasonRepository {

    /** Inserts a new season or updates an existing one; a new season's id is available on return. */
    Season save(Season season);

    Optional<Season> findById(Long id);

    /**
     * Loads the season and locks it until the transaction ends, so two concurrent requests cannot both pass the
     * rules of {@link Season#addTeam} or {@link Season#activate}. Must be called inside a transaction.
     */
    Optional<Season> findByIdForUpdate(Long id);

    Optional<Season> findByName(String name);

    /** One page of seasons, newest start date first. */
    List<Season> findPage(int firstResult, int maxResults);

    long count();

    /** Ids of the season's teams in no particular order. */
    List<Long> findTeamIds(long seasonId);

    /** Seasons that include the team, newest start date first. */
    List<Season> findByTeamId(long teamId);
}
