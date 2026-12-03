package com.basketballleague.dto;

import jakarta.json.bind.annotation.JsonbPropertyOrder;

/**
 * One row of {@code GET /api/seasons/{seasonId}/leaders}. Computed from confirmed games via a single aggregate
 * query (ADR-0001). {@code rank} starts at 1; {@code ppg} is {@code totalPoints / gamesPlayed} rounded to one
 * decimal place.
 */
@JsonbPropertyOrder({
        "rank",
        "playerId",
        "firstName",
        "lastName",
        "jerseyNumber",
        "position",
        "team",
        "gamesPlayed",
        "totalPoints",
        "ppg"
})
public record StatLeaderResponse(
        int rank,
        long playerId,
        String firstName,
        String lastName,
        int jerseyNumber,
        String position,
        TeamResponse team,
        int gamesPlayed,
        int totalPoints,
        double ppg) {
}
