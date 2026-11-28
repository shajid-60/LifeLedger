/**
 * Owner: M3 - small adapters over data that belongs to M1 and M2, so service history and
 * ownership code against these interfaces rather than other modules' entities.
 *
 * <p>Every interface is backed by the owning module's services: users and repair shops by M1
 * ({@code UserService}, {@code RepairShopQueryService}); products, access grants and warranties
 * by M2 ({@code ProductService}, {@code AccessGrantService}, {@code WarrantyService}).
 */
package com.lifeledger.lookup;
