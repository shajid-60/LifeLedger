package com.lifeledger.admin.web;

import com.lifeledger.admin.dto.RejectShopRequest;
import com.lifeledger.admin.dto.UserRolesRequest;
import com.lifeledger.admin.dto.UserStatusRequest;
import com.lifeledger.admin.service.AdminUserService;
import com.lifeledger.audit.dto.AuditEventResponse;
import com.lifeledger.audit.service.AuditQueryService;
import com.lifeledger.auth.dto.ProfileResponse;
import com.lifeledger.repairshop.domain.RepairShopStatus;
import com.lifeledger.repairshop.dto.RepairShopResponse;
import com.lifeledger.repairshop.service.RepairShopService;
import com.lifeledger.user.domain.RoleName;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Everything under /api/v1/admin is ADMIN-only (see SecurityConfig). */
@Tag(name = "Admin", description = "Accounts, repair-shop review and the audit log (ADMIN)")
@PreAuthorize("hasRole('ADMIN')")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminUserService users;
    private final RepairShopService shops;
    private final AuditQueryService audit;

    public AdminController(AdminUserService users, RepairShopService shops, AuditQueryService audit) {
        this.users = users;
        this.shops = shops;
        this.audit = audit;
    }

    @Operation(summary = "List accounts", description = "search matches name or email")
    @GetMapping("/users")
    public Page<ProfileResponse> listUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RoleName role,
            @RequestParam(required = false) Boolean enabled,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return users.list(search, role, enabled, pageable);
    }

    @Operation(summary = "Enable or disable an account")
    @PatchMapping("/users/{id}/status")
    public ProfileResponse setStatus(@PathVariable Long id, @Valid @RequestBody UserStatusRequest request) {
        return users.setEnabled(id, request.enabled());
    }

    @Operation(summary = "Replace an account's roles",
            description = "REPAIR_SHOP follows shop approval/suspension and is kept as it is")
    @PutMapping("/users/{id}/roles")
    public ProfileResponse replaceRoles(@PathVariable Long id, @Valid @RequestBody UserRolesRequest request) {
        return users.replaceRoles(id, request.roles());
    }

    @Operation(summary = "Repair shops for review", description = "e.g. ?status=PENDING; all shops when omitted")
    @GetMapping("/repair-shops")
    public Page<RepairShopResponse> listShops(
            @RequestParam(required = false) RepairShopStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return shops.listForAdmin(status, pageable);
    }

    @Operation(summary = "Approve a PENDING (or reinstate a SUSPENDED) shop; the manager gets REPAIR_SHOP")
    @PostMapping("/repair-shops/{id}/approve")
    public RepairShopResponse approve(@PathVariable Long id) {
        return shops.approve(id);
    }

    @Operation(summary = "Reject a PENDING shop, with an optional reason")
    @PostMapping("/repair-shops/{id}/reject")
    public RepairShopResponse reject(@PathVariable Long id,
                                     @Valid @RequestBody(required = false) RejectShopRequest request) {
        return shops.reject(id, request == null ? null : request.reason());
    }

    @Operation(summary = "Search the audit log",
            description = "Filter by actorId, entityType (e.g. Product), entityId, action, from (inclusive) and to (exclusive)")
    @GetMapping("/audit-events")
    public Page<AuditEventResponse> auditEvents(
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 50, sort = "occurredAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return audit.search(actorId, entityType, entityId, action, from, to, pageable);
    }
}
