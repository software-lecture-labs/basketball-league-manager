package com.basketballleague.dto;

import jakarta.json.bind.annotation.JsonbPropertyOrder;
import java.time.Instant;

/**
 * Recorded transfer returned by transfer endpoints.
 */
@JsonbPropertyOrder({"id", "playerId", "playerName", "fromTeam", "toTeam", "newJerseyNumber", "transferredAt"})
public record TransferResponse(
        long id,
        long playerId,
        String playerName,
        TeamResponse fromTeam,
        TeamResponse toTeam,
        int newJerseyNumber,
        Instant transferredAt) {
}
