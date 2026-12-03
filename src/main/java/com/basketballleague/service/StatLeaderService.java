package com.basketballleague.service;

import com.basketballleague.domain.SeasonNotFoundException;
import com.basketballleague.dto.StatLeaderResponse;
import com.basketballleague.dto.TeamResponse;
import com.basketballleague.repository.ScoringLeaderRow;
import com.basketballleague.repository.SeasonRepository;
import com.basketballleague.repository.StatLeaderRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Computes season scoring leaders from confirmed games (issue #65, ADR-0001).
 * Executes one aggregate query when the season has confirmed player stats, and only verifies season existence
 * when the result is empty so missing seasons still fail with {@link SeasonNotFoundException} (404).
 */
@ApplicationScoped
public class StatLeaderService {

    private final SeasonRepository seasonRepository;
    private final StatLeaderRepository statLeaderRepository;

    /** Required by CDI to create the proxy; never used to serve calls. */
    protected StatLeaderService() {
        this.seasonRepository = null;
        this.statLeaderRepository = null;
    }

    @Inject
    public StatLeaderService(SeasonRepository seasonRepository, StatLeaderRepository statLeaderRepository) {
        this.seasonRepository = Objects.requireNonNull(seasonRepository, "seasonRepository");
        this.statLeaderRepository = Objects.requireNonNull(statLeaderRepository, "statLeaderRepository");
    }

    public List<StatLeaderResponse> findScoringLeaders(long seasonId, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Limit must be positive, was " + limit);
        }
        final List<ScoringLeaderRow> rows = statLeaderRepository.findTopScoringLeaders(seasonId, limit);
        if (rows.isEmpty()) {
            seasonRepository.findById(seasonId).orElseThrow(() -> new SeasonNotFoundException(seasonId));
            return List.of();
        }
        final List<StatLeaderResponse> response = new ArrayList<>(rows.size());
        for (int index = 0; index < rows.size(); index++) {
            response.add(toResponse(index + 1, rows.get(index)));
        }
        return List.copyOf(response);
    }

    static double calculatePpg(int totalPoints, int gamesPlayed) {
        if (gamesPlayed <= 0) {
            throw new IllegalArgumentException("Games played must be positive, was " + gamesPlayed);
        }
        return BigDecimal.valueOf(totalPoints)
                .divide(BigDecimal.valueOf(gamesPlayed), 1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static StatLeaderResponse toResponse(int rank, ScoringLeaderRow row) {
        return new StatLeaderResponse(
                rank,
                row.playerId(),
                row.firstName(),
                row.lastName(),
                row.jerseyNumber(),
                row.position(),
                new TeamResponse(row.teamId(), row.teamName(), row.teamCity()),
                row.gamesPlayed(),
                row.totalPoints(),
                calculatePpg(row.totalPoints(), row.gamesPlayed()));
    }
}
