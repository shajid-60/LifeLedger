package com.lifeledger.user.service;

import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.user.domain.Role;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.RoleRepository;
import com.lifeledger.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * User lookups and role changes for other modules (no access checks; callers decide who may do
 * what). Used by M3's {@code UserDirectory} and by repair-shop approval.
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository users;
    private final RoleRepository roles;

    public UserService(UserRepository users, RoleRepository roles) {
        this.users = users;
        this.roles = roles;
    }

    public Optional<User> findById(Long id) {
        return users.findById(id);
    }

    public Optional<User> findByEmail(String email) {
        return users.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT));
    }

    public List<User> findAllById(Collection<Long> ids) {
        return users.findAllById(ids);
    }

    public boolean hasRole(Long userId, RoleName role) {
        return users.findById(userId).map(user -> user.hasRole(role)).orElse(false);
    }

    /** Adds the role if the user does not have it yet. */
    @Transactional
    public void grantRole(Long userId, RoleName roleName) {
        load(userId).addRole(role(roleName));
    }

    /** Removes the role if the user has it. */
    @Transactional
    public void revokeRole(Long userId, RoleName roleName) {
        load(userId).removeRole(roleName);
    }

    public Role role(RoleName roleName) {
        return roles.findByName(roleName)
                .orElseThrow(() -> new IllegalStateException("Role " + roleName + " is missing (Flyway V2)"));
    }

    private User load(Long userId) {
        return users.findById(userId).orElseThrow(() -> NotFoundException.of("User", userId));
    }
}
