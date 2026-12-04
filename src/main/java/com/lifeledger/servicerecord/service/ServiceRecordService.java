package com.lifeledger.servicerecord.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.HistoryAccessPolicy;
import com.lifeledger.lookup.ProductDirectory;
import com.lifeledger.lookup.ProductInfo;
import com.lifeledger.lookup.RepairShopDirectory;
import com.lifeledger.servicerecord.domain.Part;
import com.lifeledger.servicerecord.domain.ServiceRecord;
import com.lifeledger.servicerecord.domain.ServiceRecord.PartUsage;
import com.lifeledger.servicerecord.dto.PartUsageRequest;
import com.lifeledger.servicerecord.dto.ServiceRecordRequest;
import com.lifeledger.servicerecord.dto.ServiceRecordResponse;
import com.lifeledger.servicerecord.mapper.ServiceRecordMapper;
import com.lifeledger.servicerecord.repository.PartRepository;
import com.lifeledger.servicerecord.repository.ServiceRecordRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Business rules for service records:
 * <ul>
 *   <li>only the manager of an APPROVED repair shop can add a record, and only to an ACTIVE product;</li>
 *   <li>the owner, a holder of an active access grant and ADMIN can read a product's records;</li>
 *   <li>the creating shop can edit a record within 24 hours, as long as it is not voided;</li>
 *   <li>records are never deleted: the creating shop or ADMIN voids them with a reason.</li>
 * </ul>
 * Every change publishes an {@link AuditableEvent}.
 */
@Service
@Transactional(readOnly = true)
public class ServiceRecordService {

    static final String ENTITY = "ServiceRecord";

    private final ServiceRecordRepository records;
    private final PartRepository parts;
    private final ServiceRecordMapper mapper;
    private final ProductDirectory products;
    private final RepairShopDirectory shops;
    private final HistoryAccessPolicy access;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ServiceRecordService(ServiceRecordRepository records, PartRepository parts, ServiceRecordMapper mapper,
                                ProductDirectory products, RepairShopDirectory shops, HistoryAccessPolicy access,
                                CurrentUserProvider currentUser, ApplicationEventPublisher events, Clock clock) {
        this.records = records;
        this.parts = parts;
        this.mapper = mapper;
        this.products = products;
        this.shops = shops;
        this.access = access;
        this.currentUser = currentUser;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public ServiceRecordResponse create(Long productId, ServiceRecordRequest request) {
        Long userId = currentUser.currentUserId();
        Long shopId = shops.findApprovedShopIdByManager(userId)
                .orElseThrow(() -> new ForbiddenException("Only an approved repair shop can add service records"));
        ProductInfo product = products.findById(productId)
                .orElseThrow(() -> NotFoundException.of("Product", productId));
        if (!product.isActive()) {
            throw new ConflictException("Product " + productId + " is archived; it cannot get new service records");
        }
        Map<Part, PartUsage> wantedParts = resolveParts(request.partsOrEmpty());

        ServiceRecord record = records.save(new ServiceRecord(productId, shopId, request.serviceDate(),
                request.serviceType(), request.description().trim(), request.cost(), blankToNull(request.evidenceUrl())));
        record.replaceParts(wantedParts);
        records.flush();

        events.publishEvent(AuditableEvent.of(userId, "SERVICE_RECORD_CREATED", ENTITY, record.getId(),
                Map.of("productId", productId, "repairShopId", shopId, "serviceType", request.serviceType().name())));
        return toResponse(record);
    }

    public Page<ServiceRecordResponse> listForProduct(Long productId, Pageable pageable) {
        access.requireHistoryAccess(productId);
        Page<ServiceRecord> page = records.findByProductId(productId, pageable);
        Map<Long, String> shopNames = shops.findNames(
                page.stream().map(ServiceRecord::getRepairShopId).collect(Collectors.toSet()));
        return page.map(record -> mapper.toResponse(record, shopNames.get(record.getRepairShopId())));
    }

    /** The calling manager's approved shop's records, voided included. */
    public Page<ServiceRecordResponse> listForOwnShop(Pageable pageable) {
        Long shopId = shops.findApprovedShopIdByManager(currentUser.currentUserId())
                .orElseThrow(() -> new ForbiddenException("Only an approved repair shop has service records"));
        String shopName = shops.findNames(Set.of(shopId)).get(shopId);
        return records.findByRepairShopId(shopId, pageable).map(record -> mapper.toResponse(record, shopName));
    }

    public ServiceRecordResponse get(Long id) {
        ServiceRecord record = load(id);
        AuthenticatedUser user = currentUser.currentUser();
        boolean allowed = isCreatingShop(record, user.id())
                || products.findById(record.getProductId())
                        .map(product -> access.canViewHistory(product, user))
                        .orElse(false);
        if (!allowed) {
            throw new ForbiddenException("You may not view this service record");
        }
        return toResponse(record);
    }

    @Transactional
    public ServiceRecordResponse update(Long id, ServiceRecordRequest request) {
        ServiceRecord record = load(id);
        Long userId = currentUser.currentUserId();
        if (!isCreatingShop(record, userId)) {
            throw new ForbiddenException("Only the repair shop that created this record can change it");
        }
        if (record.isVoided()) {
            throw new ConflictException("Service record " + id + " is voided and cannot be changed");
        }
        if (!record.isEditableAt(clock.instant())) {
            throw new ConflictException("Service records can only be changed within 24 hours of creation");
        }
        Map<Part, PartUsage> wantedParts = resolveParts(request.partsOrEmpty());

        record.updateDetails(request.serviceDate(), request.serviceType(), request.description().trim(),
                request.cost(), blankToNull(request.evidenceUrl()));
        record.replaceParts(wantedParts);
        records.flush();

        events.publishEvent(AuditableEvent.of(userId, "SERVICE_RECORD_UPDATED", ENTITY, id,
                Map.of("productId", record.getProductId())));
        return toResponse(record);
    }

    @Transactional
    public void voidRecord(Long id, String reason) {
        ServiceRecord record = load(id);
        Long userId = currentUser.currentUserId();
        if (!currentUser.hasRole(HistoryAccessPolicy.ADMIN) && !isCreatingShop(record, userId)) {
            throw new ForbiddenException("Only the repair shop that created this record or an admin can void it");
        }
        if (record.isVoided()) {
            throw new ConflictException("Service record " + id + " is already voided");
        }
        String trimmed = reason.trim();
        record.voidRecord(trimmed, clock.instant());

        events.publishEvent(AuditableEvent.of(userId, "SERVICE_RECORD_VOIDED", ENTITY, id,
                Map.of("productId", record.getProductId(), "reason", trimmed)));
    }

    private ServiceRecord load(Long id) {
        return records.findWithPartsById(id).orElseThrow(() -> NotFoundException.of("Service record", id));
    }

    private boolean isCreatingShop(ServiceRecord record, Long userId) {
        Optional<Long> shopId = shops.findApprovedShopIdByManager(userId);
        return shopId.isPresent() && shopId.get().equals(record.getRepairShopId());
    }

    /** Checks the requested parts exist and are listed once; keeps the request order. */
    private Map<Part, PartUsage> resolveParts(List<PartUsageRequest> requested) {
        Set<Long> ids = new LinkedHashSet<>();
        for (PartUsageRequest line : requested) {
            if (!ids.add(line.partId())) {
                throw new BusinessRuleException("Part " + line.partId() + " is listed more than once");
            }
        }
        Map<Long, Part> found = new HashMap<>(parts.findAllById(ids).stream()
                .collect(Collectors.toMap(Part::getId, Function.identity())));
        Map<Part, PartUsage> wanted = new LinkedHashMap<>();
        for (PartUsageRequest line : requested) {
            Part part = found.get(line.partId());
            if (part == null) {
                throw NotFoundException.of("Part", line.partId());
            }
            wanted.put(part, new PartUsage(line.quantity(), line.genuineOrDefault()));
        }
        return wanted;
    }

    private ServiceRecordResponse toResponse(ServiceRecord record) {
        String shopName = shops.findNames(Set.of(record.getRepairShopId())).get(record.getRepairShopId());
        return mapper.toResponse(record, shopName);
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
