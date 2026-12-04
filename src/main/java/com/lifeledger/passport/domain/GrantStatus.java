package com.lifeledger.passport.domain;

/** Derived from revoked_at and expires_at; not stored. */
public enum GrantStatus {
    ACTIVE,
    EXPIRED,
    REVOKED
}
