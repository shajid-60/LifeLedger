package com.lifeledger.warranty.web;

import com.lifeledger.warranty.dto.WarrantyRequest;
import com.lifeledger.warranty.dto.WarrantyResponse;
import com.lifeledger.warranty.service.WarrantyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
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
import java.util.List;

@Tag(name = "Warranties", description = "Warranties attached to a product")
@RestController
@RequestMapping("/api/v1/products/{productId}/warranties")
public class WarrantyController {

    private final WarrantyService service;

    public WarrantyController(WarrantyService service) {
        this.service = service;
    }

    @Operation(summary = "Add a warranty (owner)")
    @PostMapping
    public ResponseEntity<WarrantyResponse> create(@PathVariable Long productId,
                                                   @Valid @RequestBody WarrantyRequest request) {
        WarrantyResponse created = service.create(productId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "List a product's warranties (owner, share holder, ADMIN)")
    @GetMapping
    public List<WarrantyResponse> list(@PathVariable Long productId) {
        return service.list(productId);
    }

    @Operation(summary = "Edit a warranty (owner)")
    @PutMapping("/{warrantyId}")
    public WarrantyResponse update(@PathVariable Long productId, @PathVariable Long warrantyId,
                                   @Valid @RequestBody WarrantyRequest request) {
        return service.update(productId, warrantyId, request);
    }

    @Operation(summary = "Delete a warranty (owner)")
    @DeleteMapping("/{warrantyId}")
    public ResponseEntity<Void> delete(@PathVariable Long productId, @PathVariable Long warrantyId) {
        service.delete(productId, warrantyId);
        return ResponseEntity.noContent().build();
    }
}
