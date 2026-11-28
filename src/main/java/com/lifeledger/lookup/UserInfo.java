package com.lifeledger.lookup;

/**
 * The user facts M3 needs (never the password hash).
 */
public record UserInfo(Long id, String name, String email, boolean enabled) {
}
