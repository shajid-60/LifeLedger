package com.lifeledger.user;

import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.user.domain.Role;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds M1 entities for plain unit tests (no database): roles have no public constructor and
 * ids are normally assigned by PostgreSQL, so both are set by reflection here.
 */
public final class UserFixtures {

    private UserFixtures() {
    }

    public static Role role(RoleName name) {
        Role role = BeanUtils.instantiateClass(Role.class);
        ReflectionTestUtils.setField(role, "name", name);
        return role;
    }

    /** A saved user with the given id, password hash and roles (the first role is required). */
    public static User user(Long id, String email, String passwordHash, RoleName first, RoleName... more) {
        User user = new User("User " + id, email, passwordHash, role(first));
        for (RoleName extra : more) {
            user.addRole(role(extra));
        }
        return withId(user, id);
    }

    /** Sets the database id on any entity extending BaseEntity. */
    public static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    /** The principal the JWT filter would put in the security context. */
    public static AuthenticatedUser principal(Long id, RoleName... roles) {
        Set<String> names = Arrays.stream(roles).map(Enum::name).collect(Collectors.toSet());
        return new AuthenticatedUser(id, "user" + id + "@example.com", names);
    }
}
