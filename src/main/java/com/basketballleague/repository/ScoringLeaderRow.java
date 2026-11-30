package com.basketballleague.repository;

/**
 * Aggregate projection returned by {@link StatLeaderRepository} in one query so the repository stays decoupled
 * from the {@code dto} package (ADR-0001).
 */
public record ScoringLeaderRow(
        long playerId,
        String firstName,
        String lastName,
        int jerseyNumber,
        String position,
        long teamId,
        String teamName,
        String teamCity,
        int gamesPlayed,
        int totalPoints) {
}
