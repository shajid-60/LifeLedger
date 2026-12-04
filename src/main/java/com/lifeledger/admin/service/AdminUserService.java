package com.lifeledger.admin.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.auth.dto.ProfileResponse;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.user.domain.Role;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.repository.RoleRepository;
import com.lifeledger.user.repository.UserRepository;
import com.lifeledger.user.repository.UserRepository.Filters;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Account management for admins (the /admin URL rule restricts callers to ADMIN):
 * <ul>
 *   <li>enable or disable an account; a disabled user's tokens stop working at once;</li>
 *   <li>replace a user's roles; REPAIR_SHOP is left as it is because shop approval controls it;</li>
 *   <li>an admin cannot disable themselves or remove their own ADMIN role (no lock-out).</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class AdminUserService {

    static final String ENTITY = "User";

    private final UserRepository users;
    private final RoleRepository roles;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;

    public AdminUserService(UserRepository users, RoleRepository roles, CurrentUserProvider currentUser,
                            ApplicationEventPublisher events) {
        this.users = users;
        this.roles = roles;
        this.currentUser = currentUser;
        this.events = events;
    }

    public Page<ProfileResponse> list(String search, RoleName role, Boolean enabled, Pageable pageable) {
        Specification<User> spec = (root, q, cb) -> cb.conjunction();
        for (Specification<User> filter : Arrays.asList(
                Filters.matching(search), Filters.withRole(role), Filters.enabled(enabled))) {
            if (filter != null) {
                spec = spec.and(filter);
            }
        }
        return users.findAll(spec, pageable).map(ProfileResponse::of);
    }

    @Transactional
    public ProfileResponse setEnabled(Long userId, boolean enabled) {
        Long adminId = currentUser.currentUserId();
        if (adminId.equals(userId) && !enabled) {
            throw new BusinessRuleException("You cannot disable your own account");
        }
        User user = load(userId);
        user.setEnabled(enabled);
        users.flush();
        events.publishEvent(AuditableEvent.of(adminId, enabled ? "USER_ENABLED" : "USER_DISABLED", ENTITY, userId,
                Map.of("email", user.getEmail())));
        return ProfileResponse.of(user);
    }

    @Transactional
    public ProfileResponse replaceRoles(Long userId, Set<RoleName> requested) {
        Long adminId = currentUser.currentUserId();
        User user = load(userId);
        boolean isRepairShop = user.hasRole(RoleName.REPAIR_SHOP);
        if (requested.contains(RoleName.REPAIR_SHOP) && !isRepairShop) {
            throw new BusinessRuleException("REPAIR_SHOP is granted by approving the user's repair shop");
        }
        Set<RoleName> wanted = EnumSet.copyOf(requested);
        wanted.remove(RoleName.REPAIR_SHOP);
        if (isRepairShop) {
            wanted.add(RoleName.REPAIR_SHOP);
        }
        if (adminId.equals(userId) && !wanted.contains(RoleName.ADMIN)) {
            throw new BusinessRuleException("You cannot remove your own ADMIN role");
        }

        Set<String> before = new TreeSet<>(user.roleNames());
        Set<Role> newRoles = new HashSet<>(roles.findByNameIn(wanted));
        user.replaceRoles(newRoles);
        users.flush();
        events.publishEvent(AuditableEvent.of(adminId, "USER_ROLES_CHANGED", ENTITY, userId,
                Map.of("before", before.toString(), "after", new TreeSet<>(user.roleNames()).toString())));
        return ProfileResponse.of(user);
    }

    private User load(Long userId) {
        return users.findById(userId).orElseThrow(() -> NotFoundException.of(ENTITY, userId));
    }
}
