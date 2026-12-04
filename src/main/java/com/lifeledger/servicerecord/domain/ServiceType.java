package com.lifeledger.servicerecord.domain;

/**
 * Kind of service; matches the ck_service_records_type check constraint.
 */
public enum ServiceType {
    REPAIR,
    MAINTENANCE,
    INSPECTION
}
