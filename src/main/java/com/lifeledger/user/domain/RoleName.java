package com.lifeledger.user.domain;

/**
 * The four roles, seeded by Flyway V2. Stored and used without the "ROLE_" prefix; Spring
 * Security authorities get the prefix ({@code ROLE_ADMIN}).
 */
public enum RoleName {
    ADMIN,
    SELLER,
    BUYER,
    REPAIR_SHOP
}
