package com.lifeledger.repairshop.domain;

import com.lifeledger.common.domain.BaseEntity;
import com.lifeledger.common.exception.ConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

/**
 * A repair shop and its approval state. Each user manages at most one shop (unique manager_id)
 * and licence numbers are unique. The transitions are the methods below; anything else is a 409.
 */
@Getter
@Entity
@Table(name = "repair_shops")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RepairShop extends BaseEntity {

    @Column(name = "manager_id", nullable = false, unique = true, updatable = false)
    private Long managerId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 255)
    private String address;

    @Column(name = "licence_no", nullable = false, unique = true, length = 50)
    private String licenceNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RepairShopStatus status = RepairShopStatus.PENDING;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    public RepairShop(Long managerId, String name, String address, String licenceNo) {
        this.managerId = Objects.requireNonNull(managerId);
        this.licenceNo = Objects.requireNonNull(licenceNo);
        updateProfile(name, address);
    }

    public boolean isApproved() {
        return status == RepairShopStatus.APPROVED;
    }

    public void updateProfile(String name, String address) {
        this.name = Objects.requireNonNull(name);
        this.address = Objects.requireNonNull(address);
    }

    /** A rejected applicant applies again with new details. */
    public void reapply(String name, String address, String licenceNo) {
        require(RepairShopStatus.REJECTED, "re-apply for");
        updateProfile(name, address);
        this.licenceNo = Objects.requireNonNull(licenceNo);
        this.status = RepairShopStatus.PENDING;
    }

    /** From PENDING (first approval) or SUSPENDED (reinstated). */
    public void approve(Long adminId, Instant now) {
        if (status != RepairShopStatus.PENDING && status != RepairShopStatus.SUSPENDED) {
            throw new ConflictException("Cannot approve a repair shop in state " + status);
        }
        this.status = RepairShopStatus.APPROVED;
        this.approvedBy = Objects.requireNonNull(adminId);
        this.approvedAt = Objects.requireNonNull(now);
    }

    public void reject() {
        require(RepairShopStatus.PENDING, "reject");
        this.status = RepairShopStatus.REJECTED;
    }

    public void suspend() {
        require(RepairShopStatus.APPROVED, "suspend");
        this.status = RepairShopStatus.SUSPENDED;
    }

    private void require(RepairShopStatus expected, String verb) {
        if (status != expected) {
            throw new ConflictException("Cannot " + verb + " a repair shop in state " + status);
        }
    }
}
