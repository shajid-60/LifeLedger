package com.lifeledger.ownership.dto;

import com.lifeledger.common.exception.BusinessRuleException;

import java.util.Locale;

/** Filter for {@code GET /ownership-transfers?direction=}: received, sent, or both when omitted. */
public enum TransferDirection {
    INCOMING,
    OUTGOING;

    /** Case-insensitive; null or blank means "both" (returns null). */
    public static TransferDirection parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("direction must be incoming or outgoing");
        }
    }
}
