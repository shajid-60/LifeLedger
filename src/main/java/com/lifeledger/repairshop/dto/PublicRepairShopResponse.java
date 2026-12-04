package com.lifeledger.repairshop.dto;

import com.lifeledger.repairshop.domain.RepairShop;

import java.time.Instant;

/** An approved shop in the public directory: no manager id. */
public record PublicRepairShopResponse(Long id, String name, String address, String licenceNo, Instant approvedAt) {

    public static PublicRepairShopResponse of(RepairShop shop) {
        return new PublicRepairShopResponse(shop.getId(), shop.getName(), shop.getAddress(), shop.getLicenceNo(),
                shop.getApprovedAt());
    }
}
