package com.lifeledger.auth.dto;

import com.lifeledger.user.domain.User;

import java.time.Instant;
import java.util.List;

/** An account as its owner sees it; never includes the password hash. */
public record ProfileResponse(Long id, String name, String email, List<String> roles, boolean enabled,
                              Instant createdAt) {

    public static ProfileResponse of(User user) {
        return new ProfileResponse(user.getId(), user.getName(), user.getEmail(),
                user.roleNames().stream().sorted().toList(), user.isEnabled(), user.getCreatedAt());
    }
}
