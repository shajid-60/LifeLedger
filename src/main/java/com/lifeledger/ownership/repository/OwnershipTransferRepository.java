package com.lifeledger.ownership.repository;

import com.lifeledger.ownership.domain.OwnershipTransfer;
import com.lifeledger.ownership.domain.TransferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OwnershipTransferRepository extends JpaRepository<OwnershipTransfer, Long> {

    /** Row lock so two requests cannot act on the same transfer at once (e.g. cancel vs complete). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM OwnershipTransfer t WHERE t.id = :id")
    Optional<OwnershipTransfer> findByIdForUpdate(@Param("id") Long id);

    /** Any transfer at all, whatever its status; M2 archives instead of deleting such products. */
    boolean existsByProductId(Long productId);

    boolean existsByProductIdAndStatusIn(Long productId, Collection<TransferStatus> statuses);

    Page<OwnershipTransfer> findByToUserId(Long toUserId, Pageable pageable);

    Page<OwnershipTransfer> findByFromUserId(Long fromUserId, Pageable pageable);

    @Query("SELECT t FROM OwnershipTransfer t WHERE t.fromUserId = :userId OR t.toUserId = :userId")
    Page<OwnershipTransfer> findInvolving(@Param("userId") Long userId, Pageable pageable);

    List<OwnershipTransfer> findByProductIdAndStatus(Long productId, TransferStatus status);
}
