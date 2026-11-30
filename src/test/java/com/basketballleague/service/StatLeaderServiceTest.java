package com.basketballleague.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.basketballleague.domain.SeasonNotFoundException;
import com.basketballleague.dto.StatLeaderResponse;
import com.basketballleague.dto.TeamResponse;
import com.basketballleague.entity.Season;
import com.basketballleague.repository.ScoringLeaderRow;
import com.basketballleague.repository.SeasonRepository;
import com.basketballleague.repository.StatLeaderRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StatLeaderServiceTest {

    @Mock
    private SeasonRepository seasonRepository;

    @Mock
    private StatLeaderRepository statLeaderRepository;

    private StatLeaderService service() {
        return new StatLeaderService(seasonRepository, statLeaderRepository);
    }

    @Test
    void mapsRowsInSingleRepositoryCallWithRanksAndRoundedPpg() {
        when(statLeaderRepository.findTopScoringLeaders(1L, 10)).thenReturn(List.of(
                new ScoringLeaderRow(7L, "Shane", "Larkin", 3, "PG", 1L, "Anadolu Efes", "İstanbul", 2, 41),
                new ScoringLeaderRow(15L, "Nigel", "Hayes", 11, "PF", 2L, "Fenerbahçe", "İstanbul", 3, 50),
                new ScoringLeaderRow(22L, "Walter", "Tavares", 22, "C", 3L, "Real Madrid", "Madrid", 4, 41)));

        final List<StatLeaderResponse> leaders = service().findScoringLeaders(1L, 10);

        assertThat(leaders).containsExactly(
                new StatLeaderResponse(1, 7L, "Shane", "Larkin", 3, "PG",
                        new TeamResponse(1L, "Anadolu Efes", "İstanbul"), 2, 41, 20.5),
                new StatLeaderResponse(2, 15L, "Nigel", "Hayes", 11, "PF",
                        new TeamResponse(2L, "Fenerbahçe", "İstanbul"), 3, 50, 16.7),
                new StatLeaderResponse(3, 22L, "Walter", "Tavares", 22, "C",
                        new TeamResponse(3L, "Real Madrid", "Madrid"), 4, 41, 10.3));
        verifyNoInteractions(seasonRepository);
    }

    @Test
    void returnsEmptyListWhenSeasonExistsWithoutConfirmedStats() {
        when(statLeaderRepository.findTopScoringLeaders(1L, 10)).thenReturn(List.of());
        when(seasonRepository.findById(1L)).thenReturn(Optional.of(new Season("2025-26", LocalDate.of(2025, 10, 1))));

        assertThat(service().findScoringLeaders(1L, 10)).isEmpty();
    }

    @Test
    void throwsSeasonNotFoundWhenSeasonDoesNotExist() {
        when(statLeaderRepository.findTopScoringLeaders(99L, 10)).thenReturn(List.of());
        when(seasonRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().findScoringLeaders(99L, 10))
                .isInstanceOf(SeasonNotFoundException.class);
    }

    @Test
    void rejectsNonPositiveLimitAndGamesPlayed() {
        assertThatThrownBy(() -> service().findScoringLeaders(1L, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StatLeaderService.calculatePpg(10, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
