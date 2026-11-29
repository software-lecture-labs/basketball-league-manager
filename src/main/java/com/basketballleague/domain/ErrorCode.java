package com.basketballleague.domain;

/**
 * Stable identifiers of business rule violations. The REST layer sends the name as the {@code code} member
 * of a problem details response, so a value must not be renamed once clients use it.
 */
public enum ErrorCode {
    INVALID_FIXTURE_INPUT,
    INVALID_TEAM,
    INVALID_PLAYER,
    TEAM_NOT_FOUND,
    TEAM_NOT_IN_SEASON,
    TEAM_NAME_TAKEN,
    JERSEY_NUMBER_TAKEN,
    INVALID_GAME_STATUS_TRANSITION,
    INVALID_SEASON,
    SEASON_ALREADY_STARTED,
    TEAM_ALREADY_IN_SEASON,
    SEASON_FULL,
    INVALID_GAME,
    SEASON_NOT_FOUND,
    GAME_NOT_FOUND,
    SEASON_NAME_TAKEN,
    INVALID_QUARTER_SCORE,
    OVERTIME_REQUIRED,
    PLAYER_NOT_IN_GAME,
    PLAYER_NOT_FOUND,
    SAME_TEAM_TRANSFER,
    SCORE_MISMATCH,
    INVALID_PLAYER_POINTS,
    CONCURRENT_UPDATE
}
