package com.basketballleague.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.basketballleague.domain.SeasonStatus;
import com.basketballleague.entity.Game;
import com.basketballleague.entity.Season;
import com.basketballleague.entity.Team;
import com.basketballleague.repository.GameRepository;
import com.basketballleague.repository.SeasonRepository;
import com.basketballleague.repository.TeamRepository;
import com.basketballleague.service.FixtureService;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies fixture generation atomicity and rollback against PostgreSQL 18 (issue #28).
 */
class FixtureServiceIT extends PostgresIntegrationSupport {

    @BeforeEach
    void resetDatabase() {
        resetToSeedState();
    }

    @Test
    void failureAfterFirstGameInsertRollsBackEntireFixtureAndSeasonActivation() {
        final long seasonId = createSeasonWithFourTeams();

        assertThatThrownBy(() -> inTransaction(em -> {
            final GameRepository failingRepository = new GameRepository(em) {
                @Override
                public List<Game> saveAll(List<Game> games) {
                    final List<Game> firstGame = super.saveAll(games.subList(0, 1));
                    assertThat(firstGame.getFirst().getId()).isNotNull();
                    throw new IllegalStateException("Simulated failure after first game insert");
                }
            };
            return new FixtureService(
                    new SeasonRepository(em), failingRepository, new TeamRepository(em))
                    .generateFixture(seasonId);
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("Simulated failure after first game insert");

        final List<Game> storedGames = readOnly(em -> new GameRepository(em).findBySeasonId(seasonId));
        final SeasonStatus storedStatus =
                readOnly(em -> new SeasonRepository(em).findById(seasonId).orElseThrow().getStatus());
        assertThat(storedGames).isEmpty();
        assertThat(storedStatus).isEqualTo(SeasonStatus.DRAFT);
    }

    private long createSeasonWithFourTeams() {
        return inTransaction(em -> {
            final List<Team> teams = new TeamRepository(em).findPage(0, 4);
            final Season season = new Season("Rollback Sezonu", LocalDate.of(2026, 10, 1));
            teams.forEach(team -> season.addTeam(team.getId()));
            return new SeasonRepository(em).save(season).getId();
        });
    }
}
