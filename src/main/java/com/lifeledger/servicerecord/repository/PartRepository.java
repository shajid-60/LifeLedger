package com.lifeledger.servicerecord.repository;

import com.lifeledger.servicerecord.domain.Part;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PartRepository extends JpaRepository<Part, Long> {

    boolean existsByPartNumberIgnoreCase(String partNumber);

    /** Case-insensitive match on name, part number or kind. */
    @Query("""
            SELECT p FROM Part p
            WHERE lower(p.name) LIKE lower(concat('%', :q, '%'))
               OR lower(p.partNumber) LIKE lower(concat('%', :q, '%'))
               OR lower(p.kind) LIKE lower(concat('%', :q, '%'))""")
    Page<Part> search(@Param("q") String query, Pageable pageable);
}
