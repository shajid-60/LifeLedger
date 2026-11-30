package com.lifeledger.ownership.service;

import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.lookup.WarrantyInfo;
import com.lifeledger.ownership.domain.OwnershipTransfer;
import com.lifeledger.ownership.dto.TimelineEvent;
import com.lifeledger.ownership.dto.TimelineEventType;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService.Summary;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Factory pattern: the one place that knows how to turn each kind of source (product
 * registration, service record, completed transfer, warranty) into a {@link TimelineEvent},
 * with its type, title wording and date rule. {@link TimelineService} only collects the sources
 * and sorts, so adding a new event kind means adding one factory method here.
 *
 * <p>Date rule: SERVICE and WARRANTY events carry a calendar date, so they are placed at the
 * start of that day in UTC; registration and transfers keep their exact instant.
 */
@Component
public class TimelineEventFactory {

    static final String UNKNOWN_SHOP = "a repair shop";

    public TimelineEvent registered(ProductInfo product) {
        return new TimelineEvent(product.createdAt(), TimelineEventType.OWNERSHIP,
                "Product registered: " + product.brand() + " " + product.model(), product.id(), null);
    }

    public TimelineEvent service(Summary record) {
        String shop = record.shopName() == null ? UNKNOWN_SHOP : record.shopName();
        return new TimelineEvent(startOfDay(record.serviceDate()), TimelineEventType.SERVICE,
                record.serviceType() + " by " + shop, record.id(), record.voided());
    }

    /** @param recipient the new owner, or null if the account no longer exists */
    public TimelineEvent transferCompleted(OwnershipTransfer transfer, UserInfo recipient) {
        String title = recipient == null ? "Ownership transferred" : "Ownership transferred to " + recipient.name();
        return new TimelineEvent(transfer.getCompletedAt(), TimelineEventType.OWNERSHIP, title, transfer.getId(), null);
    }

    public TimelineEvent warrantyStarted(WarrantyInfo warranty) {
        return new TimelineEvent(startOfDay(warranty.startDate()), TimelineEventType.WARRANTY,
                "Warranty started: " + warranty.provider() + " (until " + warranty.endDate() + ")",
                warranty.id(), null);
    }

    static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
