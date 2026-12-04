package com.lifeledger.servicerecord.web;

import com.lifeledger.servicerecord.dto.ServiceRecordRequest;
import com.lifeledger.servicerecord.dto.ServiceRecordResponse;
import com.lifeledger.servicerecord.dto.VoidServiceRecordRequest;
import com.lifeledger.servicerecord.service.ServiceRecordService;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Service records", description = "Repairs, maintenance and inspections recorded by approved shops")
@RestController
@RequestMapping("/api/v1")
public class ServiceRecordController {

    private final ServiceRecordService service;

    public ServiceRecordController(ServiceRecordService service) {
        this.service = service;
    }

    @Operation(summary = "Add a service record to a product (approved REPAIR_SHOP)")
    @PreAuthorize("hasRole('REPAIR_SHOP')")
    @PostMapping("/products/{productId}/service-records")
    public ResponseEntity<ServiceRecordResponse> create(@PathVariable Long productId,
                                                        @Valid @RequestBody ServiceRecordRequest request) {
        ServiceRecordResponse created = service.create(productId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/service-records/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "List a product's service records (owner, share holder, ADMIN)",
            description = "Voided records are included with voided=true")
    @GetMapping("/products/{productId}/service-records")
    public Page<ServiceRecordResponse> listForProduct(
            @PathVariable Long productId,
            @PageableDefault(size = 20, sort = "serviceDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listForProduct(productId, pageable);
    }

    @Operation(summary = "List your own shop's service records (approved REPAIR_SHOP)",
            description = "Newest service first; voided records are included with voided=true")
    @PreAuthorize("hasRole('REPAIR_SHOP')")
    @GetMapping("/service-records")
    public Page<ServiceRecordResponse> listOwnShop(
            @PageableDefault(size = 20, sort = "serviceDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listForOwnShop(pageable);
    }

    @Operation(summary = "Get one service record (creating shop, owner, share holder, ADMIN)")
    @GetMapping("/service-records/{id}")
    public ServiceRecordResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Edit a service record (creating shop, within 24 hours)")
    @PutMapping("/service-records/{id}")
    public ServiceRecordResponse update(@PathVariable Long id, @Valid @RequestBody ServiceRecordRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Void a service record with a reason (creating shop or ADMIN); never hard-deletes")
    @DeleteMapping("/service-records/{id}")
    public ResponseEntity<Void> voidRecord(@PathVariable Long id, @Valid @RequestBody VoidServiceRecordRequest request) {
        service.voidRecord(id, request.reason());
        return ResponseEntity.noContent().build();
    }
}
