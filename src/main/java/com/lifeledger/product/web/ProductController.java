package com.lifeledger.product.web;

import com.lifeledger.passport.service.QrCodeGenerator;
import com.lifeledger.product.domain.Product;
import com.lifeledger.product.domain.ProductStatus;
import com.lifeledger.product.dto.ProductRequest;
import com.lifeledger.product.dto.ProductResponse;
import com.lifeledger.product.dto.ProductUpdateRequest;
import com.lifeledger.product.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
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
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@Tag(name = "Products", description = "Register and manage your devices")
@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService service;
    private final QrCodeGenerator qrCodes;
    private final String passportBaseUrl;

    /**
     * @param passportBaseUrl where the public passport is served, e.g. the frontend's origin;
     *                        empty means "this API" ({@code <current host>/api/v1/passport/{code}})
     */
    public ProductController(ProductService service, QrCodeGenerator qrCodes,
                             @Value("${lifeledger.passport.base-url:}") String passportBaseUrl) {
        this.service = service;
        this.qrCodes = qrCodes;
        this.passportBaseUrl = passportBaseUrl;
    }

    @Operation(summary = "Register a product (SELLER)",
            description = "The category's validation strategy checks the serial number and purchase date")
    @PreAuthorize("hasRole('SELLER')")
    @PostMapping
    public ResponseEntity<ProductResponse> register(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = service.register(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "List your own products",
            description = "search matches brand, model, serial number or public code; category is LAPTOP or DESKTOP")
    @GetMapping
    public Page<ProductResponse> listOwn(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) ProductStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listOwn(search, category, status, pageable);
    }

    @Operation(summary = "Get a product (owner, ADMIN)")
    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Edit a product's details (owner, ADMIN); archived products are read-only")
    @PutMapping("/{id}")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductUpdateRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Delete a product (owner)",
            description = "Deleted if it has no service records or transfers, otherwise archived")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "QR code of the product's public passport URL (owner), as PNG")
    // No "produces" here: errors (403/404) must still be able to render as JSON ProblemDetail.
    @GetMapping("/{id}/qr")
    public ResponseEntity<byte[]> qr(@PathVariable Long id,
                                     @RequestParam(defaultValue = "" + QrCodeGenerator.DEFAULT_SIZE) int size) {
        Product product = service.requireOwned(id);
        byte[] png = qrCodes.png(passportUrl(product.getPublicCode()), size);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .body(png);
    }

    private String passportUrl(String publicCode) {
        UriComponentsBuilder base = StringUtils.hasText(passportBaseUrl)
                ? UriComponentsBuilder.fromUriString(passportBaseUrl)
                : ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/v1");
        return base.path("/passport/{code}").buildAndExpand(publicCode).toUriString();
    }
}
