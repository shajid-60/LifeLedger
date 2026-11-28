package com.lifeledger.lookup;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
class JdbcUserDirectory implements UserDirectory {

    private static final RowMapper<UserInfo> ROW = (rs, n) -> new UserInfo(
            rs.getLong("id"), rs.getString("name"), rs.getString("email"), rs.getBoolean("enabled"));

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    JdbcUserDirectory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    @Override
    public Optional<UserInfo> findById(Long userId) {
        return jdbc.query("SELECT id, name, email, enabled FROM users WHERE id = ?", ROW, userId)
                .stream().findFirst();
    }

    @Override
    public Optional<UserInfo> findByEmail(String email) {
        return jdbc.query("SELECT id, name, email, enabled FROM users WHERE lower(email) = lower(?)", ROW, email.trim())
                .stream().findFirst();
    }

    @Override
    public Map<Long, UserInfo> findAllById(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return named.query("SELECT id, name, email, enabled FROM users WHERE id IN (:ids)",
                        Map.of("ids", userIds), ROW)
                .stream().collect(Collectors.toMap(UserInfo::id, Function.identity()));
    }

    @Override
    public boolean hasRole(Long userId, String roleName) {
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                               WHERE ur.user_id = ? AND r.name = ?)""",
                Boolean.class, userId, roleName);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void grantRole(Long userId, String roleName) {
        jdbc.update("""
                INSERT INTO user_roles (user_id, role_id)
                SELECT ?, id FROM roles WHERE name = ?
                ON CONFLICT DO NOTHING""", userId, roleName);
    }
}
