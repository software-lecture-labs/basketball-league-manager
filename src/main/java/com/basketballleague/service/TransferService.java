package com.basketballleague.service;

import com.basketballleague.domain.JerseyNumberTakenException;
import com.basketballleague.domain.PlayerNotFoundException;
import com.basketballleague.domain.SameTeamTransferException;
import com.basketballleague.domain.TeamNotFoundException;
import com.basketballleague.dto.PageResponse;
import com.basketballleague.dto.TransferPlayerRequest;
import com.basketballleague.dto.TransferResponse;
import com.basketballleague.entity.Player;
import com.basketballleague.entity.Team;
import com.basketballleague.entity.Transfer;
import com.basketballleague.repository.PlayerRepository;
import com.basketballleague.repository.TeamRepository;
import com.basketballleague.repository.TransferRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Executes player transfers inside a single transaction: updates the player's team and jersey number via
 * {@link Player#transferTo(Team, int)} and records an immutable {@link Transfer} history entry together.
 * Any failure rolls back both changes atomically.
 */
@ApplicationScoped
public class TransferService {

    private final PlayerRepository playerRepository;
    private final TeamRepository teamRepository;
    private final TransferRepository transferRepository;
    private final Clock clock;

    /** Required by CDI to create the proxy; never used to serve calls. */
    protected TransferService() {
        this.playerRepository = null;
        this.teamRepository = null;
        this.transferRepository = null;
        this.clock = null;
    }

    @Inject
    public TransferService(
            PlayerRepository playerRepository,
            TeamRepository teamRepository,
            TransferRepository transferRepository,
            Clock clock) {
        this.playerRepository = Objects.requireNonNull(playerRepository, "playerRepository");
        this.teamRepository = Objects.requireNonNull(teamRepository, "teamRepository");
        this.transferRepository = Objects.requireNonNull(transferRepository, "transferRepository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Transfers a player to another team and persists the transfer history in one transaction.
     */
    @Transactional
    public TransferResponse transferPlayer(long playerId, TransferPlayerRequest request) {
        Objects.requireNonNull(request, "request");
        final Player player = findPlayer(playerId);
        final Team fromTeam = player.getTeam();
        final Team toTeam = teamRepository.findById(request.toTeamId())
                .orElseThrow(() -> new TeamNotFoundException(request.toTeamId()));

        if (fromTeam.equals(toTeam)) {
            throw new SameTeamTransferException(playerId, toTeam.getId());
        }

        final int newJerseyNumber = request.newJerseyNumber();
        if (playerRepository.existsByTeamIdAndJerseyNumber(toTeam.getId(), newJerseyNumber)) {
            throw new JerseyNumberTakenException(toTeam.getId(), newJerseyNumber);
        }

        player.transferTo(toTeam, newJerseyNumber);
        playerRepository.save(player);

        final Transfer transfer = new Transfer(player, fromTeam, toTeam, newJerseyNumber, Instant.now(clock));
        final Transfer saved = transferRepository.save(transfer);
        return TransferMapper.toResponse(saved);
    }

    public PageResponse<TransferResponse> listTransfers(int page, int size) {
        final List<TransferResponse> items = transferRepository.findPage(firstResult(page, size), size).stream()
                .map(TransferMapper::toResponse)
                .toList();
        return new PageResponse<>(items, page, size, transferRepository.count());
    }

    public PageResponse<TransferResponse> listPlayerTransfers(long playerId, int page, int size) {
        findPlayer(playerId);
        final List<TransferResponse> items = transferRepository
                .findPageByPlayerId(playerId, firstResult(page, size), size)
                .stream()
                .map(TransferMapper::toResponse)
                .toList();
        return new PageResponse<>(items, page, size, transferRepository.countByPlayerId(playerId));
    }

    private Player findPlayer(long playerId) {
        return playerRepository.findById(playerId)
                .orElseThrow(() -> new PlayerNotFoundException(playerId));
    }

    private static int firstResult(int page, int size) {
        return Math.multiplyExact(page, size);
    }
}
