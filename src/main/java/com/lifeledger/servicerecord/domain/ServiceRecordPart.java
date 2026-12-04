package com.lifeledger.servicerecord.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Join entity for the service_records ↔ parts many-to-many, carrying quantity and genuineness.
 * Created only through {@link ServiceRecord#putPart(Part, int, boolean)}.
 */
@Getter
@Entity
@Table(name = "service_record_parts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceRecordPart {

    @EmbeddedId
    private ServiceRecordPartId id;

    @MapsId("serviceRecordId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_record_id")
    private ServiceRecord serviceRecord;

    @MapsId("partId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "part_id")
    private Part part;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "is_genuine", nullable = false)
    private boolean genuine;

    ServiceRecordPart(ServiceRecord serviceRecord, Part part, int quantity, boolean genuine) {
        this.id = new ServiceRecordPartId(serviceRecord.getId(), part.getId());
        this.serviceRecord = serviceRecord;
        this.part = part;
        change(quantity, genuine);
    }

    void change(int quantity, boolean genuine) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        this.quantity = quantity;
        this.genuine = genuine;
    }
}
