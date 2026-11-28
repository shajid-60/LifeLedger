package com.lifeledger.servicerecord.domain;

import com.lifeledger.common.domain.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One service event (repair, maintenance or inspection) that an approved repair shop recorded
 * for a product. Records are never deleted: a mistake is voided with a reason, and a record can
 * only be edited by its shop within {@link #EDIT_WINDOW} of creation.
 *
 * <p>product_id and repair_shop_id are plain ids because Product (M2) and RepairShop (M1) are
 * owned by other modules.
 */
@Getter
@Entity
@Table(name = "service_records")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceRecord extends BaseEntity {

    public static final Duration EDIT_WINDOW = Duration.ofHours(24);

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "repair_shop_id", nullable = false, updatable = false)
    private Long repairShopId;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", nullable = false, length = 20)
    private ServiceType serviceType;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(precision = 10, scale = 2)
    private BigDecimal cost;

    @Column(name = "evidence_url", length = 500)
    private String evidenceUrl;

    @Column(nullable = false)
    private boolean voided;

    @Column(name = "void_reason", length = 500)
    private String voidReason;

    @Column(name = "voided_at")
    private Instant voidedAt;

    @BatchSize(size = 50)
    @OneToMany(mappedBy = "serviceRecord", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ServiceRecordPart> parts = new ArrayList<>();

    public ServiceRecord(Long productId, Long repairShopId, LocalDate serviceDate, ServiceType serviceType,
                         String description, BigDecimal cost, String evidenceUrl) {
        this.productId = Objects.requireNonNull(productId);
        this.repairShopId = Objects.requireNonNull(repairShopId);
        updateDetails(serviceDate, serviceType, description, cost, evidenceUrl);
    }

    public List<ServiceRecordPart> getParts() {
        return Collections.unmodifiableList(parts);
    }

    public void updateDetails(LocalDate serviceDate, ServiceType serviceType, String description,
                              BigDecimal cost, String evidenceUrl) {
        this.serviceDate = Objects.requireNonNull(serviceDate);
        this.serviceType = Objects.requireNonNull(serviceType);
        this.description = Objects.requireNonNull(description);
        this.cost = cost;
        this.evidenceUrl = evidenceUrl;
    }

    /** Adds the part, or changes quantity/genuineness if it is already listed. Needs a saved record. */
    public void putPart(Part part, int quantity, boolean genuine) {
        if (getId() == null) {
            throw new IllegalStateException("Save the service record before adding parts");
        }
        parts.stream()
                .filter(line -> line.getPart().getId().equals(part.getId()))
                .findFirst()
                .ifPresentOrElse(
                        line -> line.change(quantity, genuine),
                        () -> parts.add(new ServiceRecordPart(this, part, quantity, genuine)));
    }

    /**
     * Makes the parts list match {@code wanted}: updates lines in place, adds new ones and removes
     * the rest. Updating in place (rather than clear + add) avoids re-inserting a primary key that
     * Hibernate has not deleted yet.
     */
    public void replaceParts(Map<Part, PartUsage> wanted) {
        parts.removeIf(line -> wanted.keySet().stream().noneMatch(p -> p.getId().equals(line.getPart().getId())));
        wanted.forEach((part, usage) -> putPart(part, usage.quantity(), usage.genuine()));
    }

    public Instant editableUntil() {
        return getCreatedAt() == null ? null : getCreatedAt().plus(EDIT_WINDOW);
    }

    /** True while the record is not voided and is still inside the edit window. */
    public boolean isEditableAt(Instant now) {
        Instant until = editableUntil();
        return !voided && until != null && now.isBefore(until);
    }

    public void voidRecord(String reason, Instant now) {
        if (voided) {
            throw new IllegalStateException("Service record is already voided");
        }
        this.voided = true;
        this.voidReason = Objects.requireNonNull(reason);
        this.voidedAt = now;
    }

    /** Quantity and genuineness of one part on a record. */
    public record PartUsage(int quantity, boolean genuine) {
    }
}
