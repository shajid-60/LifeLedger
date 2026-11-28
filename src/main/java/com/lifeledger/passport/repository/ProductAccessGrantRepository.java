package com.lifeledger.passport.repository;

import com.lifeledger.passport.domain.ProductAccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ProductAccessGrantRepository extends JpaRepository<ProductAccessGrant, Long> {

    /** Newest first. */
    List<ProductAccessGrant> findByProductIdOrderByCreatedAtDescIdDesc(Long productId);

    Optional<ProductAccessGrant> findByIdAndProductId(Long id, Long productId);

    /** Grants not yet revoked (expired ones included). */
    List<ProductAccessGrant> findByProductIdAndRevokedAtIsNull(Long productId);

    /** True if the user holds a grant that is neither revoked nor expired at {@code now}. */
    boolean existsByProductIdAndGranteeIdAndRevokedAtIsNullAndExpiresAtAfter(Long productId, Long granteeId,
                                                                              Instant now);
}
