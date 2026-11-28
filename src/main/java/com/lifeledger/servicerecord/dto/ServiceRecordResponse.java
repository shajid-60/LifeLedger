package com.lifeledger.servicerecord.dto;

import com.lifeledger.servicerecord.domain.ServiceType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ServiceRecordResponse(
        Long id,
        Long productId,
        ShopRef repairShop,
        LocalDate serviceDate,
        ServiceType serviceType,
        String description,
        BigDecimal cost,
        String evidenceUrl,
        List<PartLineResponse> parts,
        boolean voided,
        String voidReason,
        Instant voidedAt,
        Instant editableUntil,
        Instant createdAt) {
}
