package com.lifeledger.servicerecord.domain;

import com.lifeledger.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A catalogue part that service records can list, e.g. "Battery 56Wh" / BAT-56 / BATTERY.
 */
@Getter
@Entity
@Table(name = "parts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Part extends BaseEntity {

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "part_number", nullable = false, length = 100, unique = true)
    private String partNumber;

    @Column(nullable = false, length = 50)
    private String kind;

    public Part(String name, String partNumber, String kind) {
        this.name = name;
        this.partNumber = partNumber;
        this.kind = kind;
    }
}
