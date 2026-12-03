package com.basketballleague.repository;

import com.basketballleague.entity.Game;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * JPA implementation of {@link GameRepository}.
 */
@ApplicationScoped
public class JpaGameRepository implements GameRepository {

    private final EntityManager em;

    /** Required by CDI to create the proxy; never used to serve calls. */
    protected JpaGameRepository() {
        this.em = null;
    }

    @Inject
    public JpaGameRepository(EntityManager em) {
        this.em = Objects.requireNonNull(em, "EntityManager must not be null");
    }

    /**
     * Inserts new games, such as a whole fixture, and flushes once at the end, so their generated ids are
     * available before the transaction commits. No query runs per game.
     */
    @Override
    public List<Game> saveAll(List<Game> games) {
        Objects.requireNonNull(games, "Games must not be null");
        games.forEach(em::persist);
        em.flush();
        return games;
    }

    @Override
    public Optional<Game> findById(long id) {
        return Optional.ofNullable(em.find(Game.class, id));
    }

    /**
     * Raises the game's version even when only its quarter scores or player points changed: those live in their
     * own tables, so a plain update would leave the version as it was and a confirmation could pass with stale
     * data (ADR-0004, PR #5). Called after the domain change, because JPA may apply the increment at once or at
     * commit. The flush writes it now, so the response carries the version the client must send next.
     */
    @Override
    public void forceVersionIncrement(Game game) {
        Objects.requireNonNull(game, "Game must not be null");
        em.lock(game, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        em.flush();
    }

    /**
     * The season's games ordered by round, then by id (the order they were generated in).
     */
    @Override
    public List<Game> findBySeasonId(long seasonId) {
        return em.createQuery(
                        "SELECT g FROM Game g WHERE g.seasonId = :seasonId ORDER BY g.roundNumber ASC, g.id ASC",
                        Game.class)
                .setParameter("seasonId", seasonId)
                .getResultList();
    }

    /**
     * The season's confirmed games in one query. Only confirmed games count in the standings (ADR-0001).
     * The status is a JPQL enum literal rather than a parameter: the repository may depend on entities only
     * (ADR-0001), and the literal keeps it free of the {@code domain} package.
     */
    @Override
    public List<Game> findConfirmedBySeasonId(long seasonId) {
        return em.createQuery("SELECT g FROM Game g WHERE g.seasonId = :seasonId"
                        + " AND g.status = com.basketballleague.domain.GameStatus.CONFIRMED", Game.class)
                .setParameter("seasonId", seasonId)
                .getResultList();
    }

    /**
     * The team's latest confirmed games in a season, newest round first.
     */
    @Override
    public List<Game> findRecentConfirmedBySeasonAndTeamId(long seasonId, long teamId, int limit) {
        return em.createQuery("SELECT g FROM Game g WHERE g.seasonId = :seasonId"
                        + " AND g.status = com.basketballleague.domain.GameStatus.CONFIRMED"
                        + " AND (g.homeTeamId = :teamId OR g.awayTeamId = :teamId)"
                        + " ORDER BY g.roundNumber DESC, g.id DESC", Game.class)
                .setParameter("seasonId", seasonId)
                .setParameter("teamId", teamId)
                .setMaxResults(limit)
                .getResultList();
    }
}
