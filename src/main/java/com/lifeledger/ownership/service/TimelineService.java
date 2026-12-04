package com.lifeledger.ownership.service;

import com.lifeledger.lookup.HistoryAccessPolicy;
import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.lookup.WarrantyDirectory;
import com.lifeledger.ownership.domain.OwnershipTransfer;
import com.lifeledger.ownership.domain.TransferStatus;
import com.lifeledger.ownership.dto.TimelineEvent;
import com.lifeledger.ownership.repository.OwnershipTransferRepository;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A product's life story: registration, service records (voided ones labelled), completed
 * ownership transfers and warranties, merged and sorted newest first. The events themselves are
 * built by {@link TimelineEventFactory}.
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
    private final TimelineEventFactory eventFactory;

    public TimelineService(HistoryAccessPolicy access, ServiceRecordQueryService serviceRecords,
                           OwnershipTransferRepository transfers, WarrantyDirectory warranties, UserDirectory users,
                           TimelineEventFactory eventFactory) {
        this.access = access;
        this.serviceRecords = serviceRecords;
        this.transfers = transfers;
        this.warranties = warranties;
        this.users = users;
        this.eventFactory = eventFactory;
    }

    public List<TimelineEvent> timeline(Long productId) {
        ProductInfo product = access.requireHistoryAccess(productId);
        List<TimelineEvent> events = new ArrayList<>();

        events.add(eventFactory.registered(product));
        serviceRecords.summariesForProduct(productId).forEach(record -> events.add(eventFactory.service(record)));

        List<OwnershipTransfer> completed = transfers.findByProductIdAndStatus(productId, TransferStatus.COMPLETED);
        Map<Long, UserInfo> recipients = users.findAllById(
                completed.stream().map(OwnershipTransfer::getToUserId).collect(Collectors.toSet()));
        completed.forEach(t -> events.add(eventFactory.transferCompleted(t, recipients.get(t.getToUserId()))));

        warranties.findByProduct(productId).forEach(w -> events.add(eventFactory.warrantyStarted(w)));

        events.sort(NEWEST_FIRST);
        return events;
    }
}
