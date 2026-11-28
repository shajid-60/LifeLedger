package com.lifeledger.lookup;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * User questions (M1's users / user_roles tables).
 */
public interface UserDirectory {

    Optional<UserInfo> findById(Long userId);

    /** Case-insensitive email lookup. */
    Optional<UserInfo> findByEmail(String email);

    /** Batch lookup for list responses; unknown ids are simply missing from the map. */
    Map<Long, UserInfo> findAllById(Collection<Long> userIds);

    /** True if the user has the role (name without the "ROLE_" prefix, e.g. BUYER). */
    boolean hasRole(Long userId, String roleName);

    /** Adds the role if the user does not have it yet (e.g. SELLER after receiving a product). */
    void grantRole(Long userId, String roleName);
}
