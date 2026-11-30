package com.basketballleague.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.basketballleague.dto.StatLeaderResponse;
import com.basketballleague.dto.TeamResponse;
import com.basketballleague.service.StatLeaderService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StatLeaderResourceTest {

    @Mock
    private StatLeaderService statLeaderService;

    @Test
    void getScoringLeadersReturnsListFromService() {
        final List<StatLeaderResponse> expected = List.of(new StatLeaderResponse(
                1, 7L, "Shane", "Larkin", 3, "PG", new TeamResponse(1L, "Anadolu Efes", "İstanbul"), 3, 66, 22.0));
        when(statLeaderService.findScoringLeaders(1L, 10)).thenReturn(expected);

        assertThat(new StatLeaderResource(statLeaderService).getScoringLeaders(1L, 10)).isSameAs(expected);
    }

    @Test
    void validatesSeasonIdAndLimitBounds() throws NoSuchMethodException {
        final Method method = StatLeaderResource.class.getMethod("getScoringLeaders", long.class, int.class);

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            final Validator validator = factory.getValidator();
            final StatLeaderResource target = new StatLeaderResource(null);
            assertThat(validator.forExecutables().validateParameters(target, method, new Object[] {0L, 10})).hasSize(1);
            assertThat(validator.forExecutables().validateParameters(target, method, new Object[] {1L, 0})).hasSize(1);
            assertThat(validator.forExecutables().validateParameters(target, method, new Object[] {1L, 101}))
                    .hasSize(1);
            assertThat(validator.forExecutables().validateParameters(target, method, new Object[] {1L, 10})).isEmpty();
        }
    }
}
