package com.basketballleague.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TeamStandingTest {

    private static final Long TEAM_ID = 1L;
    private static final String TEAM_NAME = "Anadolu Efes";

    @Test
    @DisplayName("of() derives played, point difference and league points from wins and losses")
    void ofDerivesTheCalculatedColumns() {
        TeamStanding standing = TeamStanding.of(TEAM_ID, TEAM_NAME, 3, 1, 330, 300,
                StandardPointsPolicy.INSTANCE);

        assertThat(standing.played()).isEqualTo(4);
        assertThat(standing.pointDifference()).isEqualTo(30);
        assertThat(standing.points()).isEqualTo(7);
    }

    @Test
    @DisplayName("Rejects a standing without team id, name or points policy")
    void rejectsMissingValues() {
        assertThatThrownBy(() -> TeamStanding.of(null, TEAM_NAME, 1, 0, 80, 70, StandardPointsPolicy.INSTANCE))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> TeamStanding.of(TEAM_ID, null, 1, 0, 80, 70, StandardPointsPolicy.INSTANCE))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> TeamStanding.of(TEAM_ID, TEAM_NAME, 1, 0, 80, 70, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("Rejects a blank team name")
    void rejectsBlankTeamName() {
        assertThatThrownBy(() -> new TeamStanding(TEAM_ID, "  ", 0, 0, 0, 0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "played={0}, won={1}, lost={2}, scored={3}, conceded={4}, diff={5}")
    @CsvSource({
            "-1, 0, 0, 0, 0, 0",     // negative played
            "1, -1, 2, 0, 0, 0",     // negative won
            "1, 2, -1, 0, 0, 0",     // negative lost
            "3, 1, 1, 0, 0, 0",      // played is not won + lost
            "1, 1, 0, -1, 0, -1",    // negative points scored
            "1, 1, 0, 0, -1, 1",     // negative points conceded
            "1, 1, 0, 80, 70, 9"     // point difference is not scored - conceded
    })
    @DisplayName("Rejects inconsistent or negative statistics")
    void rejectsInconsistentStatistics(int played, int won, int lost, int scored, int conceded, int diff) {
        assertThatThrownBy(() -> new TeamStanding(TEAM_ID, TEAM_NAME, played, won, lost, scored, conceded, diff, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
