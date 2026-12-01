package com.basketballleague.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MatchResultTest {

    private static final Long HOME = 1L;
    private static final Long AWAY = 2L;
    private static final Long OUTSIDER = 3L;

    @Test
    @DisplayName("Returns each team's own score for home and away sides")
    void scoreForReturnsTheTeamsOwnScore() {
        MatchResult result = new MatchResult(HOME, AWAY, 78, 85);

        assertThat(result.scoreFor(HOME)).isEqualTo(78);
        assertThat(result.scoreFor(AWAY)).isEqualTo(85);
        assertThat(result.winnerId()).isEqualTo(AWAY);
    }

    @Test
    @DisplayName("Rejects a score request for a team that did not play the match")
    void scoreForRejectsATeamOutsideTheMatch() {
        MatchResult result = new MatchResult(HOME, AWAY, 85, 78);

        assertThatThrownBy(() -> result.scoreFor(OUTSIDER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> result.scoreFor(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("Rejects missing team ids and a negative away score")
    void rejectsMissingTeamsAndNegativeAwayScore() {
        assertThatThrownBy(() -> new MatchResult(null, AWAY, 85, 78)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MatchResult(HOME, null, 85, 78)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MatchResult(HOME, AWAY, 85, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("isBetween ignores home and away order and rejects missing ids")
    void isBetweenIgnoresSideOrder() {
        MatchResult result = new MatchResult(HOME, AWAY, 85, 78);

        assertThat(result.isBetween(HOME, AWAY)).isTrue();
        assertThat(result.isBetween(AWAY, HOME)).isTrue();
        assertThat(result.isBetween(HOME, OUTSIDER)).isFalse();
        assertThatThrownBy(() -> result.isBetween(null, AWAY)).isInstanceOf(NullPointerException.class);
    }
}
