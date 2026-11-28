package com.lifeledger.lookup;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Component
class JdbcRepairShopDirectory implements RepairShopDirectory {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    JdbcRepairShopDirectory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    @Override
    public Optional<Long> findApprovedShopIdByManager(Long userId) {
        return jdbc.queryForList("SELECT id FROM repair_shops WHERE manager_id = ? AND status = 'APPROVED'",
                Long.class, userId).stream().findFirst();
    }

    @Override
    public Map<Long, String> findNames(Collection<Long> shopIds) {
        if (shopIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        named.query("SELECT id, name FROM repair_shops WHERE id IN (:ids)", Map.of("ids", shopIds),
                rs -> {
                    names.put(rs.getLong("id"), rs.getString("name"));
                });
        return names;
    }
}
