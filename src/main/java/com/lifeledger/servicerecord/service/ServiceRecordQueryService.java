package com.lifeledger.servicerecord.service;

import com.lifeledger.lookup.RepairShopDirectory;
import com.lifeledger.servicerecord.domain.ServiceRecord;
import com.lifeledger.servicerecord.domain.ServiceType;
import com.lifeledger.servicerecord.repository.ServiceRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Read-only service-history facts for other code (M3's timeline, M2's passport views).
 * No access checks here: callers decide who may see what.
 */
@Service
@Transactional(readOnly = true)
public class ServiceRecordQueryService {

    private final ServiceRecordRepository records;
    private final RepairShopDirectory shops;

    public ServiceRecordQueryService(ServiceRecordRepository records, RepairShopDirectory shops) {
        this.records = records;
        this.shops = shops;
    }

    /** Every record of the product, voided included, newest service date first. */
    public List<Summary> summariesForProduct(Long productId) {
        List<ServiceRecord> list = records.findByProductIdOrderByServiceDateDescIdDesc(productId);
        Map<Long, String> shopNames = shops.findNames(
                list.stream().map(ServiceRecord::getRepairShopId).collect(Collectors.toSet()));
        return list.stream()
                .map(r -> new Summary(r.getId(), r.getServiceDate(), r.getServiceType(),
                        shopNames.get(r.getRepairShopId()), r.isVoided(), r.getCreatedAt()))
                .toList();
    }

    /** Number of records that are not voided (for the public passport's "verified services" count). */
    public long countActive(Long productId) {
        return records.countByProductIdAndVoidedFalse(productId);
    }

    /** True if the product has any service record; M2 archives instead of deleting such products. */
    public boolean hasHistory(Long productId) {
        return records.existsByProductId(productId);
    }

    public record Summary(Long id, LocalDate serviceDate, ServiceType serviceType, String shopName,
                          boolean voided, Instant createdAt) {
    }
}
