package com.lifeledger.warranty.repository;

import com.lifeledger.warranty.domain.Warranty;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WarrantyRepository extends JpaRepository<Warranty, Long> {

    /** Newest warranty first. */
    List<Warranty> findByProductIdOrderByStartDateDescIdDesc(Long productId);

    Optional<Warranty> findByIdAndProductId(Long id, Long productId);
}
