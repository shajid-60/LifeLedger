package com.lifeledger.servicerecord.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Composite key of service_record_parts: (service_record_id, part_id).
 */
@Getter
@Embeddable
@EqualsAndHashCode
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceRecordPartId implements Serializable {

    @Column(name = "service_record_id")
    private Long serviceRecordId;

    @Column(name = "part_id")
    private Long partId;
}
