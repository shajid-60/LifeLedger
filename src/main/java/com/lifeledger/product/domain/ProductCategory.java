package com.lifeledger.product.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Reference data (LAPTOP, DESKTOP), seeded by Flyway V2. Read-only from the application.
 *
 * <p>{@code validationStrategy} is the Spring bean name of the
 * {@link com.lifeledger.product.validation.ProductValidationStrategy} that checks products of
 * this category (Strategy pattern): adding a category means one row plus one strategy bean.
 */
@Getter
@Entity
@Table(name = "product_categories")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "validation_strategy", nullable = false, length = 100)
    private String validationStrategy;
}
