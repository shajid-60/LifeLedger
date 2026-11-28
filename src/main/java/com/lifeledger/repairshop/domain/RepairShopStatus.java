package com.lifeledger.repairshop.domain;

/**
 * <pre>
 * PENDING --approve--> APPROVED --suspend--> SUSPENDED --approve--> APPROVED
 * PENDING --reject---> REJECTED --re-apply--> PENDING
 * </pre>
 * Only an APPROVED shop's manager holds the REPAIR_SHOP role and can add service records.
 */
public enum RepairShopStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUSPENDED
}
