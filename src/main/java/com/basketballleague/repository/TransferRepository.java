package com.basketballleague.repository;

import com.basketballleague.entity.Transfer;
import java.util.List;

/**
 * Persistence contract for {@link Transfer} records, limited to what the services use. Services depend on this
 * interface, not on the JPA implementation ({@link JpaTransferRepository}).
 */
public interface TransferRepository {

    /** Stores a new transfer; its id is available on return and constraint violations surface at once. */
    Transfer save(Transfer transfer);

    /** One page of the league's transfers, newest first. */
    List<Transfer> findPage(int firstResult, int maxResults);

    long count();

    /** One page of the player's transfers, newest first. */
    List<Transfer> findPageByPlayerId(long playerId, int firstResult, int maxResults);

    long countByPlayerId(long playerId);
}
