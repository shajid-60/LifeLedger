package com.lifeledger.warranty.domain;

import com.lifeledger.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A manufacturer or extended warranty on a product. The period is inclusive of both dates and
 * {@code endDate} must be after {@code startDate} (also a database check).
 */
@Getter
@Entity
@Table(name = "warranties")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Warranty extends BaseEntity {

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(nullable = false, length = 150)
    private String provider;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(columnDefinition = "text")
    private String terms;

    public Warranty(Long productId, String provider, LocalDate startDate, LocalDate endDate, String terms) {
        this.productId = Objects.requireNonNull(productId);
        update(provider, startDate, endDate, terms);
    }

    public void update(String provider, LocalDate startDate, LocalDate endDate, String terms) {
        if (!endDate.isAfter(startDate)) {
            throw new IllegalArgumentException("Warranty end date must be after its start date");
        }
        this.provider = Objects.requireNonNull(provider);
        this.startDate = startDate;
        this.endDate = endDate;
        this.terms = terms;
    }

    /** True if {@code day} falls inside the warranty period (both ends inclusive). */
    public boolean isActiveOn(LocalDate day) {
        return !day.isBefore(startDate) && !day.isAfter(endDate);
    }
}
