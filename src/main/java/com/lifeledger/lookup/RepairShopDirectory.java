package com.lifeledger.lookup;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Repair-shop questions (M1's repair_shops table). Mirrors {@code RepairShopQueryService};
 * delegate to it once M1 provides the implementation.
 */
public interface RepairShopDirectory {

    /** The id of the APPROVED shop this user manages, or empty if none. */
    Optional<Long> findApprovedShopIdByManager(Long userId);

    /** Shop names by id, for responses; works for shops in any status. */
    Map<Long, String> findNames(Collection<Long> shopIds);
}
