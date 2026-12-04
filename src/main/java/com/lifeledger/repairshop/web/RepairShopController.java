package com.lifeledger.repairshop.web;

import com.lifeledger.repairshop.dto.PublicRepairShopResponse;
import com.lifeledger.repairshop.dto.RepairShopRequest;
import com.lifeledger.repairshop.dto.RepairShopResponse;
import com.lifeledger.repairshop.dto.RepairShopUpdateRequest;
import com.lifeledger.repairshop.service.RepairShopService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Repair shops", description = "Apply for, browse and manage repair shops")
@RestController
@RequestMapping("/api/v1/repair-shops")
public class RepairShopController {

    private final RepairShopService service;

    public RepairShopController(RepairShopService service) {
        this.service = service;
    }

    @Operation(summary = "Apply for a repair shop (SELLER, BUYER); starts PENDING")
    @PreAuthorize("hasAnyRole('SELLER', 'BUYER')")
    @PostMapping
    public ResponseEntity<RepairShopResponse> apply(@Valid @RequestBody RepairShopRequest request) {
        RepairShopResponse created = service.apply(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/repair-shops/me").build().toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "List approved repair shops (public)", description = "search matches name or address")
    @GetMapping
    public Page<PublicRepairShopResponse> listApproved(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.listApproved(search, pageable);
    }

    @Operation(summary = "Your own repair shop and its status")
    @GetMapping("/me")
    public RepairShopResponse mine() {
        return service.mine();
    }

    @Operation(summary = "Get an approved repair shop (public)")
    @GetMapping("/{id:\\d+}")
    public PublicRepairShopResponse get(@PathVariable Long id) {
        return service.getApproved(id);
    }

    @Operation(summary = "Edit your shop's name and address (manager)")
    @PutMapping("/{id}")
    public RepairShopResponse update(@PathVariable Long id, @Valid @RequestBody RepairShopUpdateRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Suspend a repair shop (ADMIN); removes the manager's REPAIR_SHOP role")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> suspend(@PathVariable Long id) {
        service.suspend(id);
        return ResponseEntity.noContent().build();
    }
}
