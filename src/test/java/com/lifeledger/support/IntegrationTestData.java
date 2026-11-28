package com.lifeledger.support;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Inserts test rows straight into the database with plain SQL, so a module's integration
 * tests do not depend on another module's services being finished.
 *
 * <p>Every method generates unique emails, codes and numbers, so tests can run in any order
 * against the shared container without cleaning up.
 */
@TestComponent
public class IntegrationTestData {

    private final JdbcTemplate jdbc;

    public IntegrationTestData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** A short random token for unique values, e.g. "a1b2c3d4". */
    public static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** An enabled user with the given roles (ADMIN, SELLER, BUYER, REPAIR_SHOP). */
    public TestUser user(String... roles) {
        String token = unique();
        String name = "User " + token;
        String email = "user-" + token + "@example.com";
        Long id = jdbc.queryForObject("""
                INSERT INTO users (name, email, password_hash) VALUES (?, ?, 'not-a-real-hash')
                RETURNING id""", Long.class, name, email);
        for (String role : roles) {
            jdbc.update("""
                    INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE name = ?""",
                    id, role);
        }
        return new TestUser(id, name, email, Set.of(roles));
    }

    /** An ACTIVE laptop owned by {@code ownerId}; returns products.id. */
    public Long product(Long ownerId) {
        return product(ownerId, "LAPTOP");
    }

    /** An ACTIVE product of the category code (LAPTOP or DESKTOP); returns products.id. */
    public Long product(Long ownerId, String categoryCode) {
        String token = unique();
        return jdbc.queryForObject("""
                INSERT INTO products (public_code, serial_number, brand, model, purchase_date, owner_id, category_id)
                SELECT ?, ?, 'Dell', 'XPS 13', ?, ?, id FROM product_categories WHERE code = ?
                RETURNING id""",
                Long.class, "PC-" + token.toUpperCase(), "SN-" + token, LocalDate.of(2025, 1, 15),
                ownerId, categoryCode);
    }

    /** Sets products.status, e.g. "ARCHIVED". */
    public void productStatus(Long productId, String status) {
        jdbc.update("UPDATE products SET status = ? WHERE id = ?", status, productId);
    }

    /** A repair shop managed by {@code managerId} with the given status; returns repair_shops.id. */
    public Long repairShop(Long managerId, String status) {
        String token = unique();
        return jdbc.queryForObject("""
                INSERT INTO repair_shops (manager_id, name, address, licence_no, status)
                VALUES (?, ?, 'Khulna', ?, ?) RETURNING id""",
                Long.class, managerId, "Shop " + token, "LIC-" + token, status);
    }

    /** An active (not revoked, not expired) access grant: grantee may view the full history. */
    public Long accessGrant(Long productId, Long granteeId) {
        return jdbc.queryForObject("""
                INSERT INTO product_access_grants (product_id, grantee_id, expires_at)
                VALUES (?, ?, now() + INTERVAL '7 days') RETURNING id""",
                Long.class, productId, granteeId);
    }

    /** A warranty for the product; returns warranties.id. */
    public Long warranty(Long productId, String provider, LocalDate start, LocalDate end) {
        return jdbc.queryForObject("""
                INSERT INTO warranties (product_id, provider, start_date, end_date)
                VALUES (?, ?, ?, ?) RETURNING id""",
                Long.class, productId, provider, start, end);
    }

    /** A catalogue part with a unique part number; returns parts.id. */
    public Long part(String name) {
        return jdbc.queryForObject("""
                INSERT INTO parts (name, part_number, kind) VALUES (?, ?, 'OTHER') RETURNING id""",
                Long.class, name, "PN-" + unique().toUpperCase());
    }
}
