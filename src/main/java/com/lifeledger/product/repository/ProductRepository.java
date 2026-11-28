package com.lifeledger.product.repository;

import com.lifeledger.product.domain.Product;
import com.lifeledger.product.domain.ProductStatus;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.util.StringUtils;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByPublicCode(String publicCode);

    boolean existsByPublicCode(String publicCode);

    /** Serial numbers are unique per brand (two brands may reuse the same serial format). */
    boolean existsByBrandIgnoreCaseAndSerialNumberIgnoreCase(String brand, String serialNumber);

    boolean existsByBrandIgnoreCaseAndSerialNumberIgnoreCaseAndIdNot(String brand, String serialNumber, Long id);

    /** Filters for {@code GET /products}; a null or blank argument means "no filter". */
    final class Filters {

        private Filters() {
        }

        public static Specification<Product> ownedBy(Long ownerId) {
            return (root, query, cb) -> cb.equal(root.get("ownerId"), ownerId);
        }

        public static Specification<Product> inCategory(String categoryCode) {
            if (!StringUtils.hasText(categoryCode)) {
                return null;
            }
            return (root, query, cb) -> cb.equal(cb.upper(root.get("category").get("code")),
                    categoryCode.trim().toUpperCase());
        }

        public static Specification<Product> withStatus(ProductStatus status) {
            return status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status);
        }

        /** Case-insensitive "contains" over brand, model, serial number and public code. */
        public static Specification<Product> matching(String search) {
            if (!StringUtils.hasText(search)) {
                return null;
            }
            String pattern = "%" + search.trim().toLowerCase()
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            return (root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("brand")), pattern, '\\'),
                    cb.like(cb.lower(root.get("model")), pattern, '\\'),
                    cb.like(cb.lower(root.get("serialNumber")), pattern, '\\'),
                    cb.like(cb.lower(root.get("publicCode")), pattern, '\\'));
        }
    }
}
