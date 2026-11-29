package com.basketballleague.domain;

import java.io.Serial;

/**
 * Thrown when attempting to transfer a player to the team they already belong to (409).
 */
public class SameTeamTransferException extends DomainException {

    @Serial
    private static final long serialVersionUID = 1L;

    public SameTeamTransferException(long playerId, long teamId) {
        super(ErrorCode.SAME_TEAM_TRANSFER,
                "Player " + playerId + " already belongs to team " + teamId);
    }

    public SameTeamTransferException(String message) {
        super(ErrorCode.SAME_TEAM_TRANSFER, message);
    }
}
