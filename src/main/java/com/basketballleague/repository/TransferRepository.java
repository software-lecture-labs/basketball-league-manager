package com.basketballleague.repository;

import com.basketballleague.entity.Transfer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Database access for {@link Transfer} entities via JPA.
 */
@ApplicationScoped
public class TransferRepository {

    private final EntityManager em;

    /** Required by CDI to create the proxy; never used to serve calls. */
    protected TransferRepository() {
        this.em = null;
    }

    @Inject
    public TransferRepository(EntityManager em) {
        this.em = Objects.requireNonNull(em, "EntityManager must not be null");
    }

    /**
     * Persists a new transfer and flushes immediately so its generated id is available and any database
     * constraint violations surface inside the active transaction.
     */
    public Transfer save(Transfer transfer) {
        Objects.requireNonNull(transfer, "Transfer must not be null");
        em.persist(transfer);
        em.flush();
        return transfer;
    }

    public Optional<Transfer> findById(Long id) {
        Objects.requireNonNull(id, "Transfer id must not be null");
        List<Transfer> results = em.createQuery(
                        "SELECT t FROM Transfer t"
                                + " JOIN FETCH t.player"
                                + " JOIN FETCH t.fromTeam"
                                + " JOIN FETCH t.toTeam"
                                + " WHERE t.id = :id",
                        Transfer.class)
                .setParameter("id", id)
                .getResultList();
        return results.isEmpty() ? Optional.empty() : Optional.of(results.getFirst());
    }

    public List<Transfer> findPage(int firstResult, int maxResults) {
        return em.createQuery(
                        "SELECT t FROM Transfer t"
                                + " JOIN FETCH t.player"
                                + " JOIN FETCH t.fromTeam"
                                + " JOIN FETCH t.toTeam"
                                + " ORDER BY t.transferredAt DESC, t.id DESC",
                        Transfer.class)
                .setFirstResult(firstResult)
                .setMaxResults(maxResults)
                .getResultList();
    }

    public long count() {
        return em.createQuery("SELECT COUNT(t) FROM Transfer t", Long.class)
                .getSingleResult();
    }

    public List<Transfer> findPageByPlayerId(long playerId, int firstResult, int maxResults) {
        return em.createQuery(
                        "SELECT t FROM Transfer t"
                                + " JOIN FETCH t.player"
                                + " JOIN FETCH t.fromTeam"
                                + " JOIN FETCH t.toTeam"
                                + " WHERE t.player.id = :playerId"
                                + " ORDER BY t.transferredAt DESC, t.id DESC",
                        Transfer.class)
                .setParameter("playerId", playerId)
                .setFirstResult(firstResult)
                .setMaxResults(maxResults)
                .getResultList();
    }

    public long countByPlayerId(long playerId) {
        return em.createQuery("SELECT COUNT(t) FROM Transfer t WHERE t.player.id = :playerId", Long.class)
                .setParameter("playerId", playerId)
                .getSingleResult();
    }
}
