/**
 * Owner: M3 - small read (and transfer-time write) adapters over tables that belong to M1 and M2
 * (users, user_roles, repair_shops, products, product_access_grants, warranties).
 *
 * <p>M3 codes against the interfaces here, not against M1/M2 entities, so service history and
 * ownership work before those modules are merged. Each {@code Jdbc*} implementation is plain SQL.
 * When M1/M2 publish their services ({@code RepairShopQueryService}, {@code ProductAccessService},
 * {@code ProductService.changeOwner}, {@code AccessGrantService.revokeAll}), replace the body of
 * the matching implementation with a call to that service; M3's code does not change.
 */
package com.lifeledger.lookup;
