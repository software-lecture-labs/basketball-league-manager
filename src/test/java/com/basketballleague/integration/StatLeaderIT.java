package com.basketballleague.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.basketballleague.domain.SeasonNotFoundException;
import com.basketballleague.dto.StatLeaderResponse;
import com.basketballleague.entity.Game;
import com.basketballleague.entity.Player;
import com.basketballleague.entity.PlayerPoints;
import com.basketballleague.entity.QuarterScore;
import com.basketballleague.entity.Season;
import com.basketballleague.entity.Team;
import com.basketballleague.repository.GameRepository;
import com.basketballleague.repository.JpaGameRepository;
import com.basketballleague.repository.JpaPlayerRepository;
import com.basketballleague.repository.JpaSeasonRepository;
import com.basketballleague.repository.JpaStatLeaderRepository;
import com.basketballleague.repository.JpaTeamRepository;
import com.basketballleague.repository.StatLeaderRepository;
import com.basketballleague.service.StatLeaderService;
import jakarta.persistence.EntityManager;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies {@link StatLeaderRepository} and {@link StatLeaderService} against PostgreSQL 18 (issue #65):
 * top-10 PPG ranking from confirmed games only, transfer-safe aggregation, and single-query execution (no N+1).
 */
class StatLeaderIT extends PostgresIntegrationSupport {

    @BeforeEach
    void resetDatabase() {
        resetToSeedState();
    }

    @Test
    void returnsTopTenScoringLeadersFromConfirmedGamesOnlyInSingleQuery() {
        final SeedScenario scenario = inTransaction(em -> {
            final JpaTeamRepository teams = new JpaTeamRepository(em);
            final JpaPlayerRepository players = new JpaPlayerRepository(em);
            final JpaSeasonRepository seasons = new JpaSeasonRepository(em);
            final JpaGameRepository games = new JpaGameRepository(em);

            final List<Team> pickedTeams = teams.findPage(0, 3);
            final Team homeTeam = pickedTeams.get(0);
            final Team awayTeam = pickedTeams.get(1);
            final Team thirdTeam = pickedTeams.get(2);

            final Season targetSeason = seasons.save(new Season("2025-26 Ana Sezon", LocalDate.of(2025, 10, 1)));
            final Season otherSeason = seasons.save(new Season("2024-25 Eski Sezon", LocalDate.of(2024, 10, 1)));
            targetSeason.addTeam(homeTeam.getId());
            targetSeason.addTeam(awayTeam.getId());
            targetSeason.addTeam(thirdTeam.getId());
            otherSeason.addTeam(homeTeam.getId());
            otherSeason.addTeam(awayTeam.getId());

            final List<Player> homeRoster = players.findByTeamId(homeTeam.getId());
            final List<Player> awayRoster = players.findByTeamId(awayTeam.getId());

            // 6 home players + 6 away players = 12 distinct players in confirmed games (must limit to 10).
            final int[] homePtsGame1 = {28, 22, 18, 14, 10, 4}; // sum = 96
            final int[] awayPtsGame1 = {24, 20, 16, 12, 8, 2};  // sum = 82
            final List<PlayerPoints> confirmedStats1 = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                confirmedStats1.add(new PlayerPoints(homeRoster.get(i).getId(), homeTeam.getId(), homePtsGame1[i]));
                confirmedStats1.add(new PlayerPoints(awayRoster.get(i).getId(), awayTeam.getId(), awayPtsGame1[i]));
            }
            final Game confirmed1 = persistConfirmedGame(
                    games, targetSeason.getId(), 1, homeTeam.getId(), awayTeam.getId(), 96, 82, confirmedStats1);

            // Transfer top home scorer (#0, 28 pts) to awayTeam and play round 2: 28 + 32 = 60 pts / 2 games = 30.0 PPG
            final Player transferredPlayer = homeRoster.get(0);
            final int freeJersey = unusedJerseyNumber(awayRoster);
            transferredPlayer.transferTo(awayTeam, freeJersey);
            players.save(transferredPlayer);

            // Away wins round 2 against thirdTeam: transferredPlayer scores 32, awayRoster[1] scores 18 (sum = 50)
            final List<Player> thirdRoster = players.findByTeamId(thirdTeam.getId());
            final List<PlayerPoints> confirmedStats2 = List.of(
                    new PlayerPoints(transferredPlayer.getId(), awayTeam.getId(), 32),
                    new PlayerPoints(awayRoster.get(1).getId(), awayTeam.getId(), 18),
                    new PlayerPoints(thirdRoster.get(0).getId(), thirdTeam.getId(), 40));
            persistConfirmedGame(
                    games, targetSeason.getId(), 2, thirdTeam.getId(), awayTeam.getId(), 40, 50, confirmedStats2);

            // FINISHED (unconfirmed) game must NOT count toward PPG or games played.
            final Game finishedOnly = new Game(targetSeason.getId(), 3, homeTeam.getId(), thirdTeam.getId());
            finishedOnly.start();
            finishedOnly.recordQuarters(fourQuarters(25, 10));
            finishedOnly.finish();
            finishedOnly.recordPlayerPoints(List.of(
                    new PlayerPoints(homeRoster.get(5).getId(), homeTeam.getId(), 100),
                    new PlayerPoints(thirdRoster.get(0).getId(), thirdTeam.getId(), 40)));
            games.saveAll(List.of(finishedOnly));

            // Confirmed game in ANOTHER season must NOT affect targetSeason leaders.
            persistConfirmedGame(
                    games, otherSeason.getId(), 1, homeTeam.getId(), awayTeam.getId(), 99, 10,
                    List.of(
                            new PlayerPoints(homeRoster.get(5).getId(), homeTeam.getId(), 99),
                            new PlayerPoints(awayRoster.get(5).getId(), awayTeam.getId(), 10)));

            return new SeedScenario(targetSeason.getId(), confirmed1.getId(), transferredPlayer.getId(),
                    awayTeam.getId(), thirdRoster.get(0).getId());
        });

        final QueryCounter counter = new QueryCounter();
        final List<StatLeaderResponse> leaders = readOnly(em -> {
            final EntityManager countedEm = countingProxy(em, counter);
            final StatLeaderService service = new StatLeaderService(
                    new JpaSeasonRepository(countedEm), new JpaStatLeaderRepository(countedEm));
            return service.findScoringLeaders(scenario.seasonId(), 10);
        });

        assertThat(counter.nativeQueries.get()).isEqualTo(1);
        assertThat(counter.jpqlQueries.get()).isZero();
        assertThat(counter.finds.get()).isZero();

        assertThat(leaders).hasSize(10);
        // 3rd team player: 40 pts in 1 game -> 40.0 PPG (#1)
        assertThat(leaders.get(0).rank()).isEqualTo(1);
        assertThat(leaders.get(0).playerId()).isEqualTo(scenario.thirdTeamScorerId());
        assertThat(leaders.get(0).ppg()).isEqualTo(40.0);

        // Transferred player appears once with combined stats (28 + 32 = 60 over 2 games = 30.0) and new team
        assertThat(leaders.get(1).rank()).isEqualTo(2);
        assertThat(leaders.get(1).playerId()).isEqualTo(scenario.transferredPlayerId());
        assertThat(leaders.get(1).gamesPlayed()).isEqualTo(2);
        assertThat(leaders.get(1).totalPoints()).isEqualTo(60);
        assertThat(leaders.get(1).ppg()).isEqualTo(30.0);
        assertThat(leaders.get(1).team().id()).isEqualTo(scenario.transferredToTeamId());
    }

    @Test
    void emptyConfirmedSeasonReturnsEmptyListAndMissingSeasonThrows() {
        final long emptySeasonId = inTransaction(em ->
                new JpaSeasonRepository(em).save(new Season("Boş Sezon", LocalDate.of(2026, 10, 1))).getId());

        readOnly(em -> {
            final StatLeaderService service = new StatLeaderService(
                    new JpaSeasonRepository(em), new JpaStatLeaderRepository(em));
            assertThat(service.findScoringLeaders(emptySeasonId, 10)).isEmpty();
            assertThatThrownBy(() -> service.findScoringLeaders(999_999L, 10))
                    .isInstanceOf(SeasonNotFoundException.class);
            return null;
        });
    }

    private static Game persistConfirmedGame(GameRepository games, long seasonId, int round, long homeId,
            long awayId, int homeScore, int awayScore, List<PlayerPoints> stats) {
        final Game game = new Game(seasonId, round, homeId, awayId);
        game.start();
        game.recordQuarters(splitIntoFourQuarters(homeScore, awayScore));
        game.finish();
        game.recordPlayerPoints(stats);
        game.confirm(game.getVersion());
        games.saveAll(List.of(game));
        return game;
    }

    private static List<QuarterScore> splitIntoFourQuarters(int homeTotal, int awayTotal) {
        final int homeBase = homeTotal / 4;
        final int homeRem = homeTotal % 4;
        final int awayBase = awayTotal / 4;
        final int awayRem = awayTotal % 4;
        return List.of(
                new QuarterScore(1, homeBase + homeRem, awayBase + awayRem),
                new QuarterScore(2, homeBase, awayBase),
                new QuarterScore(3, homeBase, awayBase),
                new QuarterScore(4, homeBase, awayBase));
    }

    private static List<QuarterScore> fourQuarters(int homeEach, int awayEach) {
        return List.of(
                new QuarterScore(1, homeEach, awayEach),
                new QuarterScore(2, homeEach, awayEach),
                new QuarterScore(3, homeEach, awayEach),
                new QuarterScore(4, homeEach, awayEach));
    }

    private static int unusedJerseyNumber(List<Player> roster) {
        for (int candidate = 99; candidate >= 0; candidate--) {
            final int jersey = candidate;
            if (roster.stream().noneMatch(p -> p.getJerseyNumber() == jersey)) {
                return jersey;
            }
        }
        throw new IllegalStateException("No unused jersey number available");
    }

    private static EntityManager countingProxy(EntityManager delegate, QueryCounter counter) {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[] {EntityManager.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "createNativeQuery" -> counter.nativeQueries.incrementAndGet();
                        case "createQuery" -> counter.jpqlQueries.incrementAndGet();
                        case "find" -> counter.finds.incrementAndGet();
                        default -> { }
                    }
                    return method.invoke(delegate, args);
                });
    }

    private static final class QueryCounter {
        private final AtomicInteger nativeQueries = new AtomicInteger();
        private final AtomicInteger jpqlQueries = new AtomicInteger();
        private final AtomicInteger finds = new AtomicInteger();
    }

    private record SeedScenario(long seasonId, long firstGameId, long transferredPlayerId,
            long transferredToTeamId, long thirdTeamScorerId) {
    }
}
