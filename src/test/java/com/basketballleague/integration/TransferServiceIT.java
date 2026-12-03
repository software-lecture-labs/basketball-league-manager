package com.basketballleague.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.basketballleague.domain.JerseyNumberTakenException;
import com.basketballleague.domain.SameTeamTransferException;
import com.basketballleague.dto.TransferPlayerRequest;
import com.basketballleague.dto.TransferResponse;
import com.basketballleague.entity.Player;
import com.basketballleague.entity.Team;
import com.basketballleague.entity.Transfer;
import com.basketballleague.repository.JpaPlayerRepository;
import com.basketballleague.repository.JpaTeamRepository;
import com.basketballleague.repository.JpaTransferRepository;
import com.basketballleague.repository.TransferRepository;
import com.basketballleague.service.TransferService;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies {@link TransferService} atomicity and rollback against PostgreSQL 18 (Issue #62).
 */
class TransferServiceIT extends PostgresIntegrationSupport {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-29T12:00:00Z");

    private long fromTeamId;
    private long toTeamId;
    private long playerId;
    private int originalJersey;

    @BeforeEach
    void resetDatabase() {
        resetToSeedState();
        inTransactionVoid(em -> {
            final List<Team> teams = new JpaTeamRepository(em).findPage(0, 2);
            fromTeamId = teams.get(0).getId();
            toTeamId = teams.get(1).getId();
            final Player player = new JpaPlayerRepository(em).findPageByTeamId(fromTeamId, 0, 1).getFirst();
            playerId = player.getId();
            originalJersey = player.getJerseyNumber();
        });
    }

    @Test
    void successfulTransferUpdatesPlayerAndInsertsTransferInSingleTransaction() {
        final int newJersey = unusedJerseyNumber(toTeamId);

        final TransferResponse response = inTransaction(em ->
                service(em, new JpaTransferRepository(em)).transferPlayer(
                        playerId, new TransferPlayerRequest(toTeamId, newJersey)));

        assertThat(response.fromTeam().id()).isEqualTo(fromTeamId);
        assertThat(response.toTeam().id()).isEqualTo(toTeamId);
        assertThat(response.newJerseyNumber()).isEqualTo(newJersey);
        assertThat(response.transferredAt()).isEqualTo(FIXED_NOW);

        final Player stored = readOnly(em -> new JpaPlayerRepository(em).findById(playerId).orElseThrow());
        assertThat(stored.getTeam().getId()).isEqualTo(toTeamId);
        assertThat(stored.getJerseyNumber()).isEqualTo(newJersey);

        final long transferCount = readOnly(em -> new JpaTransferRepository(em).countByPlayerId(playerId));
        assertThat(transferCount).isEqualTo(1L);
    }

    @Test
    void failureAfterPlayerUpdateRollsBackBothPlayerAndTransfer() {
        final int newJersey = unusedJerseyNumber(toTeamId);

        assertThatThrownBy(() -> inTransaction(em -> {
            final TransferRepository failingRepo = new JpaTransferRepository(em) {
                @Override
                public Transfer save(Transfer transfer) {
                    throw new IllegalStateException("Simulated failure during transfer insert");
                }
            };
            return service(em, failingRepo).transferPlayer(
                    playerId, new TransferPlayerRequest(toTeamId, newJersey));
        })).isInstanceOf(IllegalStateException.class);

        final Player stored = readOnly(em -> new JpaPlayerRepository(em).findById(playerId).orElseThrow());
        assertThat(stored.getTeam().getId()).isEqualTo(fromTeamId);
        assertThat(stored.getJerseyNumber()).isEqualTo(originalJersey);
        final long count = readOnly(em -> new JpaTransferRepository(em).count());
        assertThat(count).isZero();
    }

    @Test
    void sameTeamAndTakenJerseyRejectWithoutModifyingDatabase() {
        assertThatThrownBy(() -> inTransaction(em ->
                service(em, new JpaTransferRepository(em)).transferPlayer(
                        playerId, new TransferPlayerRequest(fromTeamId, 99))))
                .isInstanceOf(SameTeamTransferException.class);

        final int takenJersey = readOnly(em ->
                new JpaPlayerRepository(em).findPageByTeamId(toTeamId, 0, 1).getFirst().getJerseyNumber());

        assertThatThrownBy(() -> inTransaction(em ->
                service(em, new JpaTransferRepository(em)).transferPlayer(
                        playerId, new TransferPlayerRequest(toTeamId, takenJersey))))
                .isInstanceOf(JerseyNumberTakenException.class);

        final Player stored = readOnly(em -> new JpaPlayerRepository(em).findById(playerId).orElseThrow());
        assertThat(stored.getTeam().getId()).isEqualTo(fromTeamId);
        assertThat(stored.getJerseyNumber()).isEqualTo(originalJersey);
        final long count = readOnly(em -> new JpaTransferRepository(em).count());
        assertThat(count).isZero();
    }

    private TransferService service(EntityManager em, TransferRepository transferRepository) {
        return new TransferService(
                new JpaPlayerRepository(em),
                new JpaTeamRepository(em),
                transferRepository,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    private int unusedJerseyNumber(long teamId) {
        for (int candidate = 99; candidate >= 0; candidate--) {
            final int num = candidate;
            final boolean taken = readOnly(em ->
                    new JpaPlayerRepository(em).existsByTeamIdAndJerseyNumber(teamId, num));
            if (!taken) {
                return num;
            }
        }
        throw new IllegalStateException("No free jersey numbers on team " + teamId);
    }
}
