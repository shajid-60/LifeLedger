package com.lifeledger.lookup;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Optional;

@Component
class JdbcProductDirectory implements ProductDirectory {

    private final JdbcTemplate jdbc;

    JdbcProductDirectory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ProductInfo> findById(Long productId) {
        return jdbc.query("""
                        SELECT id, owner_id, status, brand, model, created_at FROM products WHERE id = ?""",
                (rs, n) -> new ProductInfo(
                        rs.getLong("id"),
                        rs.getLong("owner_id"),
                        rs.getString("status"),
                        rs.getString("brand"),
                        rs.getString("model"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()),
                productId).stream().findFirst();
    }

    @Override
    public boolean hasActiveAccessGrant(Long productId, Long userId) {
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM product_access_grants
                               WHERE product_id = ? AND grantee_id = ?
                                 AND revoked_at IS NULL AND expires_at > now())""",
                Boolean.class, productId, userId);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void changeOwner(Long productId, Long newOwnerId) {
        jdbc.update("UPDATE products SET owner_id = ?, updated_at = now() WHERE id = ?", newOwnerId, productId);
    }

    @Override
    public int revokeAllAccessGrants(Long productId) {
        return jdbc.update("""
                UPDATE product_access_grants SET revoked_at = now(), updated_at = now()
                WHERE product_id = ? AND revoked_at IS NULL""", productId);
    }
}
