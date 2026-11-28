package com.lifeledger.lookup;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
class JdbcWarrantyDirectory implements WarrantyDirectory {

    private final JdbcTemplate jdbc;

    JdbcWarrantyDirectory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<WarrantyInfo> findByProduct(Long productId) {
        return jdbc.query("""
                        SELECT id, provider, start_date, end_date FROM warranties
                        WHERE product_id = ? ORDER BY start_date DESC, id DESC""",
                (rs, n) -> new WarrantyInfo(
                        rs.getLong("id"),
                        rs.getString("provider"),
                        rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class)),
                productId);
    }
}
