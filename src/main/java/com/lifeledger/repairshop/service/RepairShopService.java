package com.lifeledger.repairshop.service;

import com.lifeledger.audit.AuditableEvent;
import com.lifeledger.common.exception.ConflictException;
import com.lifeledger.common.exception.ForbiddenException;
import com.lifeledger.common.exception.NotFoundException;
import com.lifeledger.common.security.AuthenticatedUser;
import com.lifeledger.common.security.CurrentUserProvider;
import com.lifeledger.repairshop.RepairShopQueryService;
import com.lifeledger.repairshop.domain.RepairShop;
import com.lifeledger.repairshop.domain.RepairShopStatus;
import com.lifeledger.repairshop.dto.PublicRepairShopResponse;
import com.lifeledger.repairshop.dto.RepairShopRequest;
import com.lifeledger.repairshop.dto.RepairShopResponse;
import com.lifeledger.repairshop.dto.RepairShopUpdateRequest;
import com.lifeledger.repairshop.repository.RepairShopRepository;
import com.lifeledger.user.domain.RoleName;
import com.lifeledger.user.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Repair-shop applications and approval:
 * <ul>
 *   <li>a SELLER or BUYER applies (one shop per user; a rejected applicant may re-apply);</li>
 *   <li>an ADMIN approves (the manager gets REPAIR_SHOP), rejects, or suspends (the role is removed);</li>
 *   <li>the manager edits name and address while the shop is PENDING or APPROVED;</li>
 *   <li>only APPROVED shops are listed publicly.</li>
 * </ul>
 * Also the {@link RepairShopQueryService} contract for M3.
 */
@Service
@Transactional(readOnly = true)
public class RepairShopService implements RepairShopQueryService {

    static final String ENTITY = "RepairShop";
    private static final String ADMIN = RoleName.ADMIN.name();

    private final RepairShopRepository shops;
    private final UserService users;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public RepairShopService(RepairShopRepository shops, UserService users, CurrentUserProvider currentUser,
                             ApplicationEventPublisher events, Clock clock) {
        this.shops = shops;
        this.users = users;
        this.currentUser = currentUser;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public RepairShopResponse apply(RepairShopRequest request) {
        AuthenticatedUser user = currentUser.currentUser();
        if (!user.roles().contains(RoleName.SELLER.name()) && !user.roles().contains(RoleName.BUYER.name())) {
            throw new ForbiddenException("Only sellers and buyers can apply for a repair shop");
        }
        String licence = request.licenceNo().trim().toUpperCase(Locale.ROOT);
        Optional<RepairShop> existing = shops.findByManagerId(user.id());
        boolean licenceTaken = existing
                .map(shop -> shops.existsByLicenceNoIgnoreCaseAndIdNot(licence, shop.getId()))
                .orElseGet(() -> shops.existsByLicenceNoIgnoreCase(licence));
        if (licenceTaken) {
            throw new ConflictException("Licence number " + licence + " is already registered");
        }

        RepairShop shop;
        if (existing.isPresent()) {
            shop = existing.get();
            if (shop.getStatus() != RepairShopStatus.REJECTED) {
                throw new ConflictException("You already have a repair shop (status " + shop.getStatus() + ")");
            }
            shop.reapply(request.name().trim(), request.address().trim(), licence);
            shops.flush();
        } else {
            shop = shops.saveAndFlush(new RepairShop(user.id(), request.name().trim(), request.address().trim(), licence));
        }
        publish(user.id(), "REPAIR_SHOP_APPLIED", shop, Map.of("licenceNo", licence));
        return RepairShopResponse.of(shop);
    }

    /** Public directory: approved shops, optionally filtered by name or address. */
    public Page<PublicRepairShopResponse> listApproved(String search, Pageable pageable) {
        Page<RepairShop> page = StringUtils.hasText(search)
                ? shops.searchApproved("%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%", pageable)
                : shops.findByStatus(RepairShopStatus.APPROVED, pageable);
        return page.map(PublicRepairShopResponse::of);
    }

    /** Public: an approved shop; any other status is 404. */
    public PublicRepairShopResponse getApproved(Long id) {
        return shops.findByIdAndStatus(id, RepairShopStatus.APPROVED)
                .map(PublicRepairShopResponse::of)
                .orElseThrow(() -> NotFoundException.of("Repair shop", id));
    }

    /** The caller's own shop, whatever its status. */
    public RepairShopResponse mine() {
        Long userId = currentUser.currentUserId();
        return shops.findByManagerId(userId).map(RepairShopResponse::of)
                .orElseThrow(() -> new NotFoundException("You have not applied for a repair shop"));
    }

    @Transactional
    public RepairShopResponse update(Long id, RepairShopUpdateRequest request) {
        RepairShop shop = load(id);
        Long userId = currentUser.currentUserId();
        if (!shop.getManagerId().equals(userId)) {
            throw new ForbiddenException("Only the shop's manager can edit it");
        }
        if (shop.getStatus() != RepairShopStatus.PENDING && shop.getStatus() != RepairShopStatus.APPROVED) {
            throw new ConflictException("A repair shop in state " + shop.getStatus() + " cannot be edited");
        }
        shop.updateProfile(request.name().trim(), request.address().trim());
        shops.flush();
        publish(userId, "REPAIR_SHOP_UPDATED", shop, Map.of());
        return RepairShopResponse.of(shop);
    }

    /** Admin review queue; all shops when {@code status} is null. */
    public Page<RepairShopResponse> listForAdmin(RepairShopStatus status, Pageable pageable) {
        requireAdmin();
        Page<RepairShop> page = status == null ? shops.findAll(pageable) : shops.findByStatus(status, pageable);
        return page.map(RepairShopResponse::of);
    }

    @Transactional
    public RepairShopResponse approve(Long id) {
        Long adminId = requireAdmin();
        RepairShop shop = load(id);
        shop.approve(adminId, clock.instant());
        users.grantRole(shop.getManagerId(), RoleName.REPAIR_SHOP);
        shops.flush();
        publish(adminId, "REPAIR_SHOP_APPROVED", shop, Map.of("managerId", shop.getManagerId()));
        return RepairShopResponse.of(shop);
    }

    @Transactional
    public RepairShopResponse reject(Long id, String reason) {
        Long adminId = requireAdmin();
        RepairShop shop = load(id);
        shop.reject();
        shops.flush();
        Map<String, Object> details = new HashMap<>();
        if (StringUtils.hasText(reason)) {
            details.put("reason", reason.trim());
        }
        publish(adminId, "REPAIR_SHOP_REJECTED", shop, details);
        return RepairShopResponse.of(shop);
    }

    /** {@code DELETE /repair-shops/{id}}: never deletes, suspends and removes the REPAIR_SHOP role. */
    @Transactional
    public void suspend(Long id) {
        Long adminId = requireAdmin();
        RepairShop shop = load(id);
        shop.suspend();
        users.revokeRole(shop.getManagerId(), RoleName.REPAIR_SHOP);
        shops.flush();
        publish(adminId, "REPAIR_SHOP_SUSPENDED", shop, Map.of("managerId", shop.getManagerId()));
    }

    // ---- RepairShopQueryService (M1 -> M3) --------------------------------------------------

    @Override
    public boolean isApproved(Long shopId) {
        return shops.existsByIdAndStatus(shopId, RepairShopStatus.APPROVED);
    }

    @Override
    public Optional<Long> findApprovedShopIdByManager(Long userId) {
        return shops.findByManagerIdAndStatus(userId, RepairShopStatus.APPROVED).map(RepairShop::getId);
    }

    // ---------------------------------------------------------------------------------------

    private Long requireAdmin() {
        AuthenticatedUser user = currentUser.currentUser();
        if (!user.roles().contains(ADMIN)) {
            throw new ForbiddenException("Only an admin can do this");
        }
        return user.id();
    }

    private RepairShop load(Long id) {
        return shops.findById(id).orElseThrow(() -> NotFoundException.of("Repair shop", id));
    }

    private void publish(Long actorId, String action, RepairShop shop, Map<String, Object> details) {
        Map<String, Object> all = new HashMap<>(details);
        all.put("status", shop.getStatus().name());
        events.publishEvent(AuditableEvent.of(actorId, action, ENTITY, shop.getId(), all));
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
