package com.lifeledger.user.repository;

import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Locale;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Filters for {@code GET /admin/users}; each returns null (no filter) for a null argument. */
    final class Filters {

        private Filters() {
        }

        /** Case-insensitive "contains" on name or email. */
        public static Specification<User> matching(String search) {
            if (search == null || search.isBlank()) {
                return null;
            }
            String pattern = "%" + search.trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            return (root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern, '\\'),
                    cb.like(cb.lower(root.get("email")), pattern, '\\'));
        }

        public static Specification<User> withRole(RoleName role) {
            if (role == null) {
                return null;
            }
            return (root, q, cb) -> {
                q.distinct(true);
                return cb.equal(root.join("roles", JoinType.INNER).get("name"), role);
            };
        }

        public static Specification<User> enabled(Boolean enabled) {
            return enabled == null ? null : (root, q, cb) -> cb.equal(root.get("enabled"), enabled);
        }
    }
}
