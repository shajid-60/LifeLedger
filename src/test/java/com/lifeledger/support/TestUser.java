package com.lifeledger.support;

import java.util.Set;

/**
 * A user row created by {@link IntegrationTestData#user(String...)}.
 *
 * @param roles role names without the "ROLE_" prefix
 */
public record TestUser(Long id, String name, String email, Set<String> roles) {
}
