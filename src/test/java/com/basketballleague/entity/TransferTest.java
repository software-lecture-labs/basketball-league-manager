package com.basketballleague.entity;

import static com.basketballleague.support.EntityIds.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.basketballleague.domain.InvalidPlayerException;
import com.basketballleague.domain.SameTeamTransferException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TransferTest {

    private static final Instant TRANSFERRED_AT = Instant.parse("2026-11-29T12:00:00Z");
    private static final int JERSEY = 23;

    private final Team fromTeam = withId(new Team("Anadolu Efes", "İstanbul"), 1L);
    private final Team toTeam = withId(new Team("Fenerbahçe", "İstanbul"), 2L);
    private final Player player = withId(new Player(fromTeam, "Shane", "Larkin", 0, Position.PG), 10L);

    @Test
    @DisplayName("Records the player, both teams, the new jersey number and the time")
    void recordsAllTransferDetails() {
        Transfer transfer = new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT);

        assertThat(transfer.getId()).isNull();
        assertThat(transfer.getPlayer()).isSameAs(player);
        assertThat(transfer.getFromTeam()).isSameAs(fromTeam);
        assertThat(transfer.getToTeam()).isSameAs(toTeam);
        assertThat(transfer.getNewJerseyNumber()).isEqualTo(JERSEY);
        assertThat(transfer.getTransferredAt()).isEqualTo(TRANSFERRED_AT);
    }

    @Test
    @DisplayName("Rejects a transfer without player, teams or time")
    void rejectsMissingRequiredFields() {
        assertThatThrownBy(() -> new Transfer(null, fromTeam, toTeam, JERSEY, TRANSFERRED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Transfer(player, null, toTeam, JERSEY, TRANSFERRED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Transfer(player, fromTeam, null, JERSEY, TRANSFERRED_AT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Transfer(player, fromTeam, toTeam, JERSEY, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("Rejects a transfer to the same team instance")
    void rejectsTransferToTheSameInstance() {
        assertThatThrownBy(() -> new Transfer(player, fromTeam, fromTeam, JERSEY, TRANSFERRED_AT))
                .isInstanceOf(SameTeamTransferException.class);
    }

    @Test
    @DisplayName("Rejects a transfer to another copy of the same team")
    void rejectsTransferToAnEqualTeam() {
        Team sameTeamLoadedAgain = withId(new Team("Anadolu Efes", "İstanbul"), 1L);

        assertThatThrownBy(() -> new Transfer(player, fromTeam, sameTeamLoadedAgain, JERSEY, TRANSFERRED_AT))
                .isInstanceOf(SameTeamTransferException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {Player.MIN_JERSEY_NUMBER, Player.MAX_JERSEY_NUMBER})
    @DisplayName("Accepts new jersey numbers on the 0-99 boundaries")
    void acceptsBoundaryJerseyNumbers(int number) {
        Transfer transfer = new Transfer(player, fromTeam, toTeam, number, TRANSFERRED_AT);

        assertThat(transfer.getNewJerseyNumber()).isEqualTo(number);
    }

    @ParameterizedTest
    @ValueSource(ints = {Player.MIN_JERSEY_NUMBER - 1, Player.MAX_JERSEY_NUMBER + 1, Integer.MIN_VALUE,
            Integer.MAX_VALUE})
    @DisplayName("Rejects new jersey numbers outside 0-99")
    void rejectsOutOfRangeJerseyNumbers(int number) {
        assertThatThrownBy(() -> new Transfer(player, fromTeam, toTeam, number, TRANSFERRED_AT))
                .isInstanceOf(InvalidPlayerException.class);
    }

    @Test
    @DisplayName("Two transfers are equal only when they share a database id")
    void equalityFollowsTheDatabaseId() {
        Transfer first = withId(new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT), 50L);
        Transfer sameRow = withId(new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT), 50L);
        Transfer otherRow = withId(new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT), 51L);

        assertThat(first).isEqualTo(first).isEqualTo(sameRow).isNotEqualTo(otherRow);
        assertThat(first).isNotEqualTo(null).isNotEqualTo("Transfer");
        assertThat(first).hasSameHashCodeAs(otherRow);
    }

    @Test
    @DisplayName("Unsaved transfers are not equal to each other")
    void unsavedTransfersAreNotEqual() {
        Transfer unsaved = new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT);
        Transfer anotherUnsaved = new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT);
        Transfer saved = withId(new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT), 50L);

        assertThat(unsaved).isNotEqualTo(anotherUnsaved).isNotEqualTo(saved);
    }

    @Test
    @DisplayName("toString shows ids instead of loading related entities")
    void toStringShowsIds() {
        Transfer transfer = withId(new Transfer(player, fromTeam, toTeam, JERSEY, TRANSFERRED_AT), 50L);

        assertThat(transfer).hasToString("Transfer{id=50, player=10, from=1, to=2, newJerseyNumber=23, "
                + "transferredAt=2026-11-29T12:00:00Z}");
    }

    @Test
    @DisplayName("toString does not fail on an empty instance created by JPA")
    void toStringToleratesAnEmptyJpaInstance() {
        Transfer empty = new Transfer();

        assertThat(empty).hasToString("Transfer{id=null, player=null, from=null, to=null, newJerseyNumber=0, "
                + "transferredAt=null}");
    }
}
