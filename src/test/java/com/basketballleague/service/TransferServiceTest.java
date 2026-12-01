package com.basketballleague.service;

import static com.basketballleague.support.EntityIds.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.basketballleague.domain.JerseyNumberTakenException;
import com.basketballleague.domain.PlayerNotFoundException;
import com.basketballleague.domain.SameTeamTransferException;
import com.basketballleague.domain.TeamNotFoundException;
import com.basketballleague.dto.PageResponse;
import com.basketballleague.dto.TransferPlayerRequest;
import com.basketballleague.dto.TransferResponse;
import com.basketballleague.entity.Player;
import com.basketballleague.entity.Position;
import com.basketballleague.entity.Team;
import com.basketballleague.entity.Transfer;
import com.basketballleague.repository.PlayerRepository;
import com.basketballleague.repository.TeamRepository;
import com.basketballleague.repository.TransferRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransferServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-29T12:00:00Z");

    private PlayerRepository playerRepository;
    private TeamRepository teamRepository;
    private TransferRepository transferRepository;
    private TransferService transferService;

    @BeforeEach
    void setUp() {
        playerRepository = mock(PlayerRepository.class);
        teamRepository = mock(TeamRepository.class);
        transferRepository = mock(TransferRepository.class);
        transferService = new TransferService(
                playerRepository,
                teamRepository,
                transferRepository,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void transfersPlayerAndRecordsHistory() {
        final Team fromTeam = teamWithId(1L, "Anadolu Efes", "İstanbul");
        final Team toTeam = teamWithId(2L, "Fenerbahçe", "İstanbul");
        final Player player = playerWithId(10L, fromTeam, "Shane", "Larkin", 0, Position.PG);

        when(playerRepository.findById(10L)).thenReturn(Optional.of(player));
        when(teamRepository.findById(2L)).thenReturn(Optional.of(toTeam));
        when(playerRepository.existsByTeamIdAndJerseyNumber(2L, 11)).thenReturn(false);
        when(playerRepository.save(player)).thenReturn(player);
        when(transferRepository.save(any(Transfer.class))).thenAnswer(inv -> {
            final Transfer t = inv.getArgument(0);
            return withId(t, 50L);
        });

        final TransferResponse response = transferService.transferPlayer(10L, new TransferPlayerRequest(2L, 11));

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.playerId()).isEqualTo(10L);
        assertThat(response.playerName()).isEqualTo("Shane Larkin");
        assertThat(response.fromTeam().id()).isEqualTo(1L);
        assertThat(response.toTeam().id()).isEqualTo(2L);
        assertThat(response.newJerseyNumber()).isEqualTo(11);
        assertThat(response.transferredAt()).isEqualTo(FIXED_NOW);
        assertThat(player.getTeam()).isEqualTo(toTeam);
        assertThat(player.getJerseyNumber()).isEqualTo(11);
    }

    @Test
    void throwsPlayerNotFoundWhenPlayerMissing() {
        when(playerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.transferPlayer(99L, new TransferPlayerRequest(2L, 5)))
                .isInstanceOf(PlayerNotFoundException.class);
        verify(transferRepository, never()).save(any());
    }

    @Test
    void throwsTeamNotFoundWhenTargetTeamMissing() {
        final Team fromTeam = teamWithId(1L, "Anadolu Efes", "İstanbul");
        final Player player = playerWithId(10L, fromTeam, "Shane", "Larkin", 0, Position.PG);
        when(playerRepository.findById(10L)).thenReturn(Optional.of(player));
        when(teamRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.transferPlayer(10L, new TransferPlayerRequest(99L, 5)))
                .isInstanceOf(TeamNotFoundException.class);
        verify(transferRepository, never()).save(any());
    }

    @Test
    void throwsSameTeamTransferWhenTargetEqualsCurrentTeam() {
        final Team fromTeam = teamWithId(1L, "Anadolu Efes", "İstanbul");
        final Player player = playerWithId(10L, fromTeam, "Shane", "Larkin", 0, Position.PG);
        when(playerRepository.findById(10L)).thenReturn(Optional.of(player));
        when(teamRepository.findById(1L)).thenReturn(Optional.of(fromTeam));

        assertThatThrownBy(() -> transferService.transferPlayer(10L, new TransferPlayerRequest(1L, 5)))
                .isInstanceOf(SameTeamTransferException.class);
        verify(transferRepository, never()).save(any());
    }

    @Test
    void throwsJerseyNumberTakenWhenTargetTeamUsesNumber() {
        final Team fromTeam = teamWithId(1L, "Anadolu Efes", "İstanbul");
        final Team toTeam = teamWithId(2L, "Fenerbahçe", "İstanbul");
        final Player player = playerWithId(10L, fromTeam, "Shane", "Larkin", 0, Position.PG);
        when(playerRepository.findById(10L)).thenReturn(Optional.of(player));
        when(teamRepository.findById(2L)).thenReturn(Optional.of(toTeam));
        when(playerRepository.existsByTeamIdAndJerseyNumber(2L, 11)).thenReturn(true);

        assertThatThrownBy(() -> transferService.transferPlayer(10L, new TransferPlayerRequest(2L, 11)))
                .isInstanceOf(JerseyNumberTakenException.class);
        verify(transferRepository, never()).save(any());
    }

    @Test
    void listsTransfersWithPagination() {
        final Team fromTeam = teamWithId(1L, "Anadolu Efes", "İstanbul");
        final Team toTeam = teamWithId(2L, "Fenerbahçe", "İstanbul");
        final Player player = playerWithId(10L, toTeam, "Shane", "Larkin", 11, Position.PG);
        final Transfer transfer = withId(new Transfer(player, fromTeam, toTeam, 11, FIXED_NOW), 50L);

        when(transferRepository.findPage(0, 20)).thenReturn(List.of(transfer));
        when(transferRepository.count()).thenReturn(1L);

        final PageResponse<TransferResponse> page = transferService.listTransfers(0, 20);

        assertThat(page.totalItems()).isEqualTo(1L);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().getFirst().id()).isEqualTo(50L);
    }

    @Test
    void listsTransfersOfOnePlayerFromTheRequestedPage() {
        final Team fromTeam = teamWithId(1L, "Anadolu Efes", "İstanbul");
        final Team toTeam = teamWithId(2L, "Fenerbahçe", "İstanbul");
        final Player player = playerWithId(10L, toTeam, "Shane", "Larkin", 11, Position.PG);
        final Transfer transfer = withId(new Transfer(player, fromTeam, toTeam, 11, FIXED_NOW), 50L);

        when(playerRepository.findById(10L)).thenReturn(Optional.of(player));
        when(transferRepository.findPageByPlayerId(10L, 20, 20)).thenReturn(List.of(transfer));
        when(transferRepository.countByPlayerId(10L)).thenReturn(21L);

        final PageResponse<TransferResponse> page = transferService.listPlayerTransfers(10L, 1, 20);

        assertThat(page.page()).isEqualTo(1);
        assertThat(page.totalItems()).isEqualTo(21L);
        assertThat(page.items()).extracting(TransferResponse::id).containsExactly(50L);
    }

    @Test
    void listingTransfersOfAnUnknownPlayerFailsWithoutQueryingHistory() {
        when(playerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.listPlayerTransfers(99L, 0, 20))
                .isInstanceOf(PlayerNotFoundException.class);
        verify(transferRepository, never()).findPageByPlayerId(anyLong(), anyInt(), anyInt());
    }

    @Test
    void rejectsAMissingRequestBeforeTouchingTheDatabase() {
        assertThatThrownBy(() -> transferService.transferPlayer(10L, null))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(playerRepository, teamRepository, transferRepository);
    }

    private static Team teamWithId(long id, String name, String city) {
        return withId(new Team(name, city), id);
    }

    private static Player playerWithId(long id, Team team, String first, String last, int number, Position pos) {
        return withId(new Player(team, first, last, number, pos), id);
    }
}
