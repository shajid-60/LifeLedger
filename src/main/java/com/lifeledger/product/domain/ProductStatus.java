package com.lifeledger.product.domain;

/**
 * ACTIVE products can be edited, serviced and transferred. A product with history is never
 * deleted; deleting it sets ARCHIVED, which keeps its passport readable.
 */
public enum ProductStatus {
    ACTIVE,
    ARCHIVED
}
