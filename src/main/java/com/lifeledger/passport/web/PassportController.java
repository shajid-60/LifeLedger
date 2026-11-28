package com.lifeledger.passport.web;

import com.lifeledger.passport.dto.AccessGrantRequest;
import com.lifeledger.passport.dto.AccessGrantResponse;
import com.lifeledger.passport.dto.FullPassportResponse;
import com.lifeledger.passport.dto.PublicPassportResponse;
import com.lifeledger.passport.service.AccessGrantService;
import com.lifeledger.passport.service.PassportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@Tag(name = "Passport", description = "Public and shared product passports, and access grants")
@RestController
@RequestMapping("/api/v1")
public class PassportController {

    private final PassportService passports;
    private final AccessGrantService grants;

    public PassportController(PassportService passports, AccessGrantService grants) {
        this.passports = passports;
        this.grants = grants;
    }

    @Operation(summary = "Share a product's full history with a BUYER by email (owner)",
            description = "expiresAt is optional: 30 days by default, at most 365 days")
    @PostMapping("/products/{productId}/access-grants")
    public ResponseEntity<AccessGrantResponse> grant(@PathVariable Long productId,
                                                     @Valid @RequestBody AccessGrantRequest request) {
        AccessGrantResponse created = grants.grant(productId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "List a product's access grants with their status (owner)")
    @GetMapping("/products/{productId}/access-grants")
    public List<AccessGrantResponse> listGrants(@PathVariable Long productId) {
        return grants.list(productId);
    }

    @Operation(summary = "Revoke an access grant (owner)")
    @DeleteMapping("/products/{productId}/access-grants/{grantId}")
    public ResponseEntity<Void> revoke(@PathVariable Long productId, @PathVariable Long grantId) {
        grants.revoke(productId, grantId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Public passport (anyone with the QR code)",
            description = "Model, category, verified service count and dates, warranty and verification labels; "
                    + "no serial number and no owner")
    @GetMapping("/passport/{publicCode}")
    public PublicPassportResponse publicView(@PathVariable String publicCode) {
        return passports.publicView(publicCode);
    }

    @Operation(summary = "Full passport (owner, BUYER with an active grant, ADMIN)")
    @GetMapping("/passport/{publicCode}/full")
    public FullPassportResponse fullView(@PathVariable String publicCode) {
        return passports.fullView(publicCode);
    }
}
