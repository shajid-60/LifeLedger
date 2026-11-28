package com.lifeledger.product.domain;

import com.lifeledger.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A registered device and the root of its digital passport.
 *
 * <p>{@code publicCode} is the random, unguessable code printed in the QR; it never changes.
 * {@code ownerId} is a plain id because users belong to M1; it changes only when an ownership
 * transfer completes ({@link #changeOwner}).
 */
@Getter
@Entity
@Table(name = "products")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product extends BaseEntity {

    @Column(name = "public_code", nullable = false, unique = true, updatable = false, length = 32)
    private String publicCode;

    @Column(name = "serial_number", nullable = false, length = 100)
    private String serialNumber;

    @Column(nullable = false, length = 100)
    private String brand;

    @Column(nullable = false, length = 100)
    private String model;

    @Column(name = "purchase_date")
    private LocalDate purchaseDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductStatus status = ProductStatus.ACTIVE;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    /** Tiny reference table, so loading it eagerly costs nothing and avoids lazy-loading errors. */
    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false, updatable = false)
    private ProductCategory category;

    public Product(String publicCode, ProductCategory category, Long ownerId,
                   String serialNumber, String brand, String model, LocalDate purchaseDate) {
        this.publicCode = Objects.requireNonNull(publicCode);
        this.category = Objects.requireNonNull(category);
        this.ownerId = Objects.requireNonNull(ownerId);
        updateDetails(serialNumber, brand, model, purchaseDate);
    }

    public void updateDetails(String serialNumber, String brand, String model, LocalDate purchaseDate) {
        this.serialNumber = Objects.requireNonNull(serialNumber);
        this.brand = Objects.requireNonNull(brand);
        this.model = Objects.requireNonNull(model);
        this.purchaseDate = purchaseDate;
    }

    public boolean isOwnedBy(Long userId) {
        return ownerId.equals(userId);
    }

    public boolean isActive() {
        return status == ProductStatus.ACTIVE;
    }

    public void archive() {
        if (!isActive()) {
            throw new IllegalStateException("Product is already archived");
        }
        status = ProductStatus.ARCHIVED;
    }

    public void changeOwner(Long newOwnerId) {
        this.ownerId = Objects.requireNonNull(newOwnerId);
    }
}
