package com.lifeledger.lookup;

import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.domain.User;
import com.lifeledger.user.service.UserService;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** {@link UserDirectory} backed by M1's {@code UserService}. */
@Component
class UserDirectoryAdapter implements UserDirectory {

    private final UserService users;

    UserDirectoryAdapter(UserService users) {
        this.users = users;
    }

    @Override
    public Optional<UserInfo> findById(Long userId) {
        return users.findById(userId).map(UserDirectoryAdapter::toInfo);
    }

    @Override
    public Optional<UserInfo> findByEmail(String email) {
        return users.findByEmail(email).map(UserDirectoryAdapter::toInfo);
    }

    @Override
    public Map<Long, UserInfo> findAllById(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return users.findAllById(userIds).stream()
                .map(UserDirectoryAdapter::toInfo)
                .collect(Collectors.toMap(UserInfo::id, Function.identity()));
    }

    @Override
    public boolean hasRole(Long userId, String roleName) {
        return users.hasRole(userId, RoleName.valueOf(roleName));
    }

    @Override
    public void grantRole(Long userId, String roleName) {
        users.grantRole(userId, RoleName.valueOf(roleName));
    }

    private static UserInfo toInfo(User user) {
        return new UserInfo(user.getId(), user.getName(), user.getEmail(), user.isEnabled());
    }
}
