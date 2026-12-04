package com.lifeledger.servicerecord.web;

import com.lifeledger.servicerecord.dto.PartRequest;
import com.lifeledger.servicerecord.dto.PartResponse;
import com.lifeledger.servicerecord.service.PartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Parts", description = "Part catalogue used by service records")
@RestController
@RequestMapping("/api/v1/parts")
public class PartController {

    private final PartService parts;

    public PartController(PartService parts) {
        this.parts = parts;
    }

    @Operation(summary = "List parts", description = "Optional search on name, part number or kind")
    @GetMapping
    public Page<PartResponse> list(@RequestParam(required = false) String search,
                                   @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC)
                                   Pageable pageable) {
        return parts.list(search, pageable);
    }

    @Operation(summary = "Add a part (REPAIR_SHOP or ADMIN)")
    @PreAuthorize("hasAnyRole('REPAIR_SHOP', 'ADMIN')")
    @PostMapping
    public ResponseEntity<PartResponse> create(@Valid @RequestBody PartRequest request) {
        PartResponse created = parts.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }
}
