package com.lifeledger.servicerecord.repository;

import com.lifeledger.servicerecord.domain.ServiceRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceRecordRepository extends JpaRepository<ServiceRecord, Long> {

    /** Loads the record with its parts in one query. */
    @EntityGraph(attributePaths = {"parts", "parts.part"})
    Optional<ServiceRecord> findWithPartsById(Long id);

    Page<ServiceRecord> findByProductId(Long productId, Pageable pageable);

    /** A repair shop's own records (GET /service-records). */
    Page<ServiceRecord> findByRepairShopId(Long repairShopId, Pageable pageable);

    /** Every record of a product, voided included, newest service first (timeline). */
    List<ServiceRecord> findByProductIdOrderByServiceDateDescIdDesc(Long productId);

    long countByProductIdAndVoidedFalse(Long productId);

    boolean existsByProductId(Long productId);
}
