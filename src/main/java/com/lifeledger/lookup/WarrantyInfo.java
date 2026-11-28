package com.lifeledger.lookup;

import java.time.LocalDate;

public record WarrantyInfo(Long id, String provider, LocalDate startDate, LocalDate endDate) {
}
