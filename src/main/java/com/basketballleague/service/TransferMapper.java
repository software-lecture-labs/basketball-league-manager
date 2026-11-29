package com.basketballleague.service;

import com.basketballleague.dto.TransferResponse;
import com.basketballleague.entity.Player;
import com.basketballleague.entity.Transfer;

/**
 * Maps {@link Transfer} entities to {@link TransferResponse} DTOs.
 */
final class TransferMapper {

    private TransferMapper() {
    }

    static TransferResponse toResponse(Transfer transfer) {
        final Player player = transfer.getPlayer();
        final String fullName = player.getFirstName() + " " + player.getLastName();
        return new TransferResponse(
                transfer.getId(),
                player.getId(),
                fullName,
                TeamMapper.toResponse(transfer.getFromTeam()),
                TeamMapper.toResponse(transfer.getToTeam()),
                transfer.getNewJerseyNumber(),
                transfer.getTransferredAt()
        );
    }
}
