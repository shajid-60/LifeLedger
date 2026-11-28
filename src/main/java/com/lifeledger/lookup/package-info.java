/**
 * Owner: M3 - small adapters over data that belongs to M1 and M2, so service history and
 * ownership code against these interfaces rather than other modules' entities.
 *
 * <p>Products, access grants and warranties ({@link com.lifeledger.lookup.ProductDirectory},
 * {@link com.lifeledger.lookup.WarrantyDirectory}) are backed by M2's services. Users and repair
 * shops are still plain SQL ({@code Jdbc*}); when M1 publishes its services
 * ({@code RepairShopQueryService}, a user service), replace the body of the matching
 * implementation with a call to that service; M3's code does not change.
 */
package com.lifeledger.lookup;
