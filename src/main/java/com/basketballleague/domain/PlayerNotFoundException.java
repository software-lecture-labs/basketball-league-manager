package com.basketballleague.domain;

import java.io.Serial;

/**
 * Thrown when a requested player does not exist (404).
 */
public class PlayerNotFoundException extends RecordNotFoundException {

    @Serial
    private static final long serialVersionUID = 1L;

    public PlayerNotFoundException(long playerId) {
        super(ErrorCode.PLAYER_NOT_FOUND, "Player not found: " + playerId);
    }
}
