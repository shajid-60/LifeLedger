package com.lifeledger.ownership.repository;

import com.lifeledger.ownership.domain.OwnershipHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OwnershipHistoryRepository extends JpaRepository<OwnershipHistory, Long> {

    Optional<OwnershipHistory> findByProductIdAndOwnedToIsNull(Long productId);

    List<OwnershipHistory> findByProductIdOrderByOwnedFromDesc(Long productId);

    boolean existsByProductId(Long productId);
}
