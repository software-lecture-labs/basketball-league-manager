package com.basketballleague.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StatLeaderRepositoryTest {

    @Mock
    private EntityManager em;

    @Mock
    private Query query;

    private StatLeaderRepository repository;

    @BeforeEach
    void setUp() {
        repository = new JpaStatLeaderRepository(em);
    }

    @Test
    void findTopScoringLeadersRunsSingleAggregateSqlQueryAndMapsRows() {
        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(em.createNativeQuery(sqlCaptor.capture())).thenReturn(query);
        when(query.setParameter(1, 5L)).thenReturn(query);
        when(query.setParameter(2, 10)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.<Object[]>of(
                new Object[] {7L, "Shane", "Larkin", (short) 3, "PG", 1L, "Anadolu Efes", "İstanbul", 4L, 86L}));

        final List<ScoringLeaderRow> result = repository.findTopScoringLeaders(5L, 10);

        assertThat(result).containsExactly(
                new ScoringLeaderRow(7L, "Shane", "Larkin", 3, "PG", 1L, "Anadolu Efes", "İstanbul", 4, 86));
        assertThat(sqlCaptor.getValue())
                .contains("FROM player_game_stats")
                .contains("JOIN games")
                .contains("JOIN players")
                .contains("JOIN teams")
                .contains("'CONFIRMED'")
                .contains("GROUP BY")
                .contains("ORDER BY")
                .contains("LIMIT");
        verify(em).createNativeQuery(anyString());
        verifyNoMoreInteractions(em);
    }

    @Test
    void rejectsNonPositiveLimitBeforeQueryingDatabase() {
        assertThatThrownBy(() -> repository.findTopScoringLeaders(1L, 0))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(em);
    }
}
