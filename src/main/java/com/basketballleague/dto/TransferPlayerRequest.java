package com.basketballleague.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Request body for transferring a player to another team ({@code POST /api/players/{id}/transfers}).
 */
public record TransferPlayerRequest(
        @NotNull @Positive Long toTeamId,
        @NotNull @Min(0) @Max(MAX_JERSEY_NUMBER) Integer newJerseyNumber) {

    static final int MAX_JERSEY_NUMBER = 99;
}
