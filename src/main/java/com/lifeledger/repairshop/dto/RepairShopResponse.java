package com.lifeledger.repairshop.dto;

import com.lifeledger.repairshop.domain.RepairShop;
import com.lifeledger.repairshop.domain.RepairShopStatus;

import java.time.Instant;

/**
 * A shop as its manager or an admin sees it. The public list uses {@link PublicRepairShopResponse}.
 */
public record RepairShopResponse(
        Long id,
        Long managerId,
        String name,
        String address,
        String licenceNo,
        RepairShopStatus status,
        Long approvedBy,
        Instant approvedAt,
        Instant createdAt) {

    public static RepairShopResponse of(RepairShop shop) {
        return new RepairShopResponse(shop.getId(), shop.getManagerId(), shop.getName(), shop.getAddress(),
                shop.getLicenceNo(), shop.getStatus(), shop.getApprovedBy(), shop.getApprovedAt(), shop.getCreatedAt());
    }
}
