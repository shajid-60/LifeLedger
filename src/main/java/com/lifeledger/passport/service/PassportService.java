package com.lifeledger.passport.service;

import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.lookup.UserDirectory;
import com.lifeledger.lookup.UserInfo;
import com.lifeledger.ownership.dto.UserRef;
import com.lifeledger.ownership.service.OwnershipHistoryService;
import com.lifeledger.ownership.service.TimelineService;
import com.lifeledger.passport.dto.FullPassportResponse;
import com.lifeledger.passport.dto.PassportLabel;
import com.lifeledger.passport.dto.PublicPassportResponse;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.dto.CategoryResponse;
import com.lifeledger.product.dto.ProductResponse;
import com.lifeledger.product.service.ProductService;
import com.lifeledger.servicerecord.dto.ServiceRecordResponse;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService;
import com.lifeledger.servicerecord.service.ServiceRecordQueryService.Summary;
import com.lifeledger.servicerecord.service.ServiceRecordService;
import com.lifeledger.warranty.domain.Warranty;
import com.lifeledger.warranty.dto.WarrantyResponse;
import com.lifeledger.warranty.service.WarrantyService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The two passport views behind a product's public code: the limited public one anyone can
 * open from the QR, and the full one for the owner, a buyer with an active grant, or an ADMIN.
 * Service, ownership and timeline data come from M3's services.
 */
@Service
@Transactional(readOnly = true)
public class PassportService {

    private static final Sort NEWEST_SERVICE_FIRST = Sort.by(Sort.Order.desc("serviceDate"), Sort.Order.desc("id"));

    private final ProductService products;
    private final WarrantyService warranties;
    private final AccessGrantService grants;
    private final ServiceRecordQueryService serviceSummaries;
    private final ServiceRecordService serviceRecords;
    private final OwnershipHistoryService ownershipHistory;
    private final TimelineService timeline;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final Clock clock;

    public PassportService(ProductService products, WarrantyService warranties, AccessGrantService grants,
                           ServiceRecordQueryService serviceSummaries, ServiceRecordService serviceRecords,
                           OwnershipHistoryService ownershipHistory, TimelineService timeline, UserDirectory users,
                           CurrentUserProvider currentUser, Clock clock) {
        this.products = products;
        this.warranties = warranties;
        this.grants = grants;
        this.serviceSummaries = serviceSummaries;
        this.serviceRecords = serviceRecords;
        this.ownershipHistory = ownershipHistory;
        this.timeline = timeline;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** Anyone: no serial number, no owner, no shop details. */
    public PublicPassportResponse publicView(String publicCode) {
        Product product = load(publicCode);
        LocalDate today = LocalDate.now(clock);
        List<Summary> summaries = serviceSummaries.summariesForProduct(product.getId());
        List<Warranty> productWarranties = warranties.findByProduct(product.getId());

        List<LocalDate> serviceDates = summaries.stream().filter(s -> !s.voided()).map(Summary::serviceDate).toList();
        boolean underWarranty = productWarranties.stream().anyMatch(w -> w.isActiveOn(today));
        return new PublicPassportResponse(
                product.getId(),
                product.getPublicCode(),
                product.getBrand(),
                product.getModel(),
                CategoryResponse.of(product.getCategory()),
                product.getStatus(),
                product.getCreatedAt(),
                serviceDates.size(),
                serviceDates,
                serviceDates.isEmpty() ? null : serviceDates.getFirst(),
                underWarranty,
                labels(product, summaries, productWarranties, today));
    }

    /** Owner, holder of an active access grant, or ADMIN. */
    public FullPassportResponse fullView(String publicCode) {
        Product product = load(publicCode);
        Long productId = product.getId();
        AuthenticatedUser user = currentUser.currentUser();
        boolean allowed = user.roles().contains(ProductService.ADMIN)
                || product.isOwnedBy(user.id())
                || grants.hasActiveGrant(productId, user.id());
        if (!allowed) {
            throw new ForbiddenException("The owner has not shared this product's full history with you");
        }

        LocalDate today = LocalDate.now(clock);
        List<Warranty> productWarranties = warranties.findByProduct(productId);
        List<ServiceRecordResponse> records = serviceRecords
                .listForProduct(productId, Pageable.unpaged(NEWEST_SERVICE_FIRST)).getContent();
        String ownerName = users.findById(product.getOwnerId()).map(UserInfo::name).orElse(null);

        return new FullPassportResponse(
                ProductResponse.of(product),
                new UserRef(product.getOwnerId(), ownerName),
                labels(product, serviceSummaries.summariesForProduct(productId), productWarranties, today),
                productWarranties.stream().map(w -> WarrantyResponse.of(w, today)).toList(),
                records,
                ownershipHistory.historyFor(productId),
                timeline.timeline(productId));
    }

    private Product load(String publicCode) {
        return products.findByPublicCode(publicCode)
                .orElseThrow(() -> new NotFoundException("No passport with code " + publicCode));
    }

    static List<PassportLabel> labels(Product product, List<Summary> summaries, List<Warranty> productWarranties,
                                      LocalDate today) {
        List<PassportLabel> labels = new ArrayList<>();
        boolean verified = summaries.stream().anyMatch(s -> !s.voided());
        labels.add(verified ? PassportLabel.VERIFIED_SERVICE_HISTORY : PassportLabel.NO_SERVICE_HISTORY);
        if (summaries.stream().anyMatch(Summary::voided)) {
            labels.add(PassportLabel.HAS_VOIDED_RECORDS);
        }
        if (productWarranties.stream().anyMatch(w -> w.isActiveOn(today))) {
            labels.add(PassportLabel.UNDER_WARRANTY);
        } else if (!productWarranties.isEmpty()) {
            labels.add(PassportLabel.WARRANTY_EXPIRED);
        }
        if (!product.isActive()) {
            labels.add(PassportLabel.ARCHIVED);
        }
        return labels;
    }
}
