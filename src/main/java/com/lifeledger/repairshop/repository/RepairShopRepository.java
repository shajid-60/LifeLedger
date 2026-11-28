package com.lifeledger.repairshop.repository;

import com.lifeledger.repairshop.domain.RepairShop;
import com.lifeledger.repairshop.domain.RepairShopStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RepairShopRepository extends JpaRepository<RepairShop, Long> {

    Optional<RepairShop> findByManagerId(Long managerId);

    Optional<RepairShop> findByIdAndStatus(Long id, RepairShopStatus status);

    Optional<RepairShop> findByManagerIdAndStatus(Long managerId, RepairShopStatus status);

    boolean existsByIdAndStatus(Long id, RepairShopStatus status);

    boolean existsByLicenceNoIgnoreCase(String licenceNo);

    boolean existsByLicenceNoIgnoreCaseAndIdNot(String licenceNo, Long id);

    Page<RepairShop> findByStatus(RepairShopStatus status, Pageable pageable);

    /** Approved shops whose name or address contains {@code search} (case-insensitive). */
    @Query("""
            SELECT s FROM RepairShop s
            WHERE s.status = com.lifeledger.repairshop.domain.RepairShopStatus.APPROVED
              AND (LOWER(s.name) LIKE :pattern ESCAPE '\\' OR LOWER(s.address) LIKE :pattern ESCAPE '\\')""")
    Page<RepairShop> searchApproved(@Param("pattern") String pattern, Pageable pageable);
}
