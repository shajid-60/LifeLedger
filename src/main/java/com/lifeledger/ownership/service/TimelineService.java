package com.lifeledger.ownership.service;

import com.lifeledger.lookup.HistoryAccessPolicy;
import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.lookup.WarrantyDirectory;
import com.lifeledger.ownership.domain.OwnershipTransfer;
import com.lifeledger.ownership.domain.TransferStatus;
import com.lifeledger.ownership.dto.TimelineEvent;
import com.lifeledger.ownership.dto.TimelineEventType;
import com.lifeledger.ownership.repository.OwnershipTransferRepository;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A product's life story: registration, service records (voided ones labelled), completed
 * ownership transfers and warranties, merged and sorted newest first.
 */
@Service
@Transactional(readOnly = true)
public class TimelineService {

    static final Comparator<TimelineEvent> NEWEST_FIRST = Comparator
            .comparing(TimelineEvent::date).reversed()
            .thenComparing(TimelineEvent::type)
            .thenComparing(TimelineEvent::refId, Comparator.reverseOrder());

    private final HistoryAccessPolicy access;
    private final ServiceRecordQueryService serviceRecords;
    private final OwnershipTransferRepository transfers;
    private final WarrantyDirectory warranties;
    private final UserDirectory users;

    public TimelineService(HistoryAccessPolicy access, ServiceRecordQueryService serviceRecords,
                           OwnershipTransferRepository transfers, WarrantyDirectory warranties, UserDirectory users) {
        this.access = access;
        this.serviceRecords = serviceRecords;
        this.transfers = transfers;
        this.warranties = warranties;
        this.users = users;
    }

    public List<TimelineEvent> timeline(Long productId) {
        ProductInfo product = access.requireHistoryAccess(productId);
        List<TimelineEvent> events = new ArrayList<>();

        events.add(new TimelineEvent(product.createdAt(), TimelineEventType.OWNERSHIP,
                "Product registered: " + product.brand() + " " + product.model(), product.id(), null));

        serviceRecords.summariesForProduct(productId).forEach(record -> events.add(new TimelineEvent(
                startOfDay(record.serviceDate()), TimelineEventType.SERVICE,
                record.serviceType() + " by " + (record.shopName() == null ? "a repair shop" : record.shopName()),
                record.id(), record.voided())));

        List<OwnershipTransfer> completed = transfers.findByProductIdAndStatus(productId, TransferStatus.COMPLETED);
        Map<Long, UserInfo> recipients = users.findAllById(
                completed.stream().map(OwnershipTransfer::getToUserId).collect(Collectors.toSet()));
        completed.forEach(t -> {
            UserInfo to = recipients.get(t.getToUserId());
            String title = to == null ? "Ownership transferred" : "Ownership transferred to " + to.name();
            events.add(new TimelineEvent(t.getCompletedAt(), TimelineEventType.OWNERSHIP, title, t.getId(), null));
        });

        warranties.findByProduct(productId).forEach(w -> events.add(new TimelineEvent(
                startOfDay(w.startDate()), TimelineEventType.WARRANTY,
                "Warranty started: " + w.provider() + " (until " + w.endDate() + ")", w.id(), null)));

        events.sort(NEWEST_FIRST);
        return events;
    }

    private static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
