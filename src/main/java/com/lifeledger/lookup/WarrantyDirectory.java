package com.lifeledger.lookup;

import java.util.List;

/**
 * Warranty questions (M2's warranties table), used by the timeline.
 */
public interface WarrantyDirectory {

    List<WarrantyInfo> findByProduct(Long productId);
}
