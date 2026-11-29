package com.basketballleague.entity;

import com.basketballleague.domain.InvalidPlayerException;
import com.basketballleague.domain.SameTeamTransferException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/**
 * Immutable history record of a player transferring from one team to another.
 * Created together with {@link Player#transferTo(Team, int)} inside a single transaction.
 */
@Entity
@Table(name = "transfers")
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_team_id", nullable = false)
    private Team fromTeam;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_team_id", nullable = false)
    private Team toTeam;

    @Column(name = "new_jersey_number", nullable = false)
    private int newJerseyNumber;

    @Column(name = "transferred_at", nullable = false)
    private Instant transferredAt;

    /** Required by JPA. */
    protected Transfer() {
    }

    public Transfer(Player player, Team fromTeam, Team toTeam, int newJerseyNumber, Instant transferredAt) {
        this.player = Objects.requireNonNull(player, "Player must not be null");
        this.fromTeam = Objects.requireNonNull(fromTeam, "From team must not be null");
        this.toTeam = Objects.requireNonNull(toTeam, "To team must not be null");
        this.transferredAt = Objects.requireNonNull(transferredAt, "Transfer timestamp must not be null");
        if (fromTeam == toTeam || fromTeam.equals(toTeam)) {
            throw new SameTeamTransferException("Cannot transfer player to the same team: " + toTeam.getName());
        }
        if (newJerseyNumber < Player.MIN_JERSEY_NUMBER || newJerseyNumber > Player.MAX_JERSEY_NUMBER) {
            throw new InvalidPlayerException("Jersey number must be between 0 and 99, was " + newJerseyNumber);
        }
        this.newJerseyNumber = newJerseyNumber;
    }

    public Long getId() {
        return id;
    }

    public Player getPlayer() {
        return player;
    }

    public Team getFromTeam() {
        return fromTeam;
    }

    public Team getToTeam() {
        return toTeam;
    }

    public int getNewJerseyNumber() {
        return newJerseyNumber;
    }

    public Instant getTransferredAt() {
        return transferredAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Transfer other = (Transfer) o;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Transfer{id=" + id
                + ", player=" + (player != null ? player.getId() : null)
                + ", from=" + (fromTeam != null ? fromTeam.getId() : null)
                + ", to=" + (toTeam != null ? toTeam.getId() : null)
                + ", newJerseyNumber=" + newJerseyNumber
                + ", transferredAt=" + transferredAt + '}';
    }
}
