package com.lifeledger.passport.dto;

/**
 * Verification labels on the public passport, so a buyer can judge a device at a glance.
 */
public enum PassportLabel {
    /** At least one service record from an approved repair shop that has not been voided. */
    VERIFIED_SERVICE_HISTORY,
    /** No (non-voided) service record yet. */
    NO_SERVICE_HISTORY,
    /** Some service records were voided by the shop or an admin (corrections are visible, never hidden). */
    HAS_VOIDED_RECORDS,
    /** A warranty covers today. */
    UNDER_WARRANTY,
    /** Warranties exist but all have ended (or not yet started). */
    WARRANTY_EXPIRED,
    /** The owner deleted a product that had history; it is kept read-only. */
    ARCHIVED
}
