package com.lifeledger.lookup;

import com.lifeledger.warranty.service.WarrantyService;
import org.springframework.stereotype.Component;

import java.util.List;

/** {@link WarrantyDirectory} backed by M2's {@code WarrantyService}. */
@Component
class WarrantyDirectoryAdapter implements WarrantyDirectory {

    private final WarrantyService warranties;

    WarrantyDirectoryAdapter(WarrantyService warranties) {
        this.warranties = warranties;
    }

    @Override
    public List<WarrantyInfo> findByProduct(Long productId) {
        return warranties.findByProduct(productId).stream()
                .map(w -> new WarrantyInfo(w.getId(), w.getProvider(), w.getStartDate(), w.getEndDate()))
                .toList();
    }
}
